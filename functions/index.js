const crypto = require("node:crypto");
const nodemailer = require("nodemailer");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, Timestamp } = require("firebase-admin/firestore");
const { defineSecret } = require("firebase-functions/params");
const { HttpsError, onCall } = require("firebase-functions/v2/https");
const { assessLinkRisk } = require("./linkRisk");

initializeApp();

const db = getFirestore();
const smtpHost = defineSecret("SMTP_HOST");
const smtpPort = defineSecret("SMTP_PORT");
const smtpUser = defineSecret("SMTP_USER");
const smtpPassword = defineSecret("SMTP_PASSWORD");
const smtpFrom = defineSecret("SMTP_FROM");
const cooldownMs = 24 * 60 * 60 * 1000;
const pendingTimeoutMs = 5 * 60 * 1000;

exports.checkLinkRisk = onCall(
  {
    region: "us-central1",
    timeoutSeconds: 10,
    maxInstances: 5,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in before running the evaluation.");
    }

    const url = typeof request.data?.url === "string" ? request.data.url : "";
    if (!url.trim() || url.length > 2048) {
      throw new HttpsError("invalid-argument", "Provide a URL up to 2048 characters.");
    }

    return assessLinkRisk(url);
  }
);

exports.sendTrustedLocationAlert = onCall(
  {
    region: "us-central1",
    secrets: [smtpHost, smtpPort, smtpUser, smtpPassword, smtpFrom],
    timeoutSeconds: 30,
    maxInstances: 5,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Sign in before using trusted-location alerts.");
    }

    const email = request.auth.token.email;
    if (typeof email !== "string" || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      throw new HttpsError("failed-precondition", "Your account needs a valid email address.");
    }

    const locationId = typeof request.data?.locationId === "string"
      ? request.data.locationId
      : "";
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(locationId)) {
      throw new HttpsError("invalid-argument", "Invalid trusted-location identifier.");
    }

    const userId = request.auth.uid;
    const locationRef = db.collection("users").doc(userId)
      .collection("trusted_locations").doc(locationId);
    const locationSnapshot = await locationRef.get();
    if (!locationSnapshot.exists) {
      throw new HttpsError("not-found", "This trusted location no longer exists.");
    }

    const locationName = String(locationSnapshot.get("name") || "a trusted location")
      .replace(/[<>]/g, "")
      .slice(0, 60);
    const hashedId = crypto.createHash("sha256")
      .update(`${userId}:${locationId}`)
      .digest("hex");
    const alertRef = db.collection("trusted_location_alerts").doc(hashedId);
    const now = Date.now();

    const reservation = await db.runTransaction(async (transaction) => {
      const current = await transaction.get(alertRef);
      const lastAlertAt = current.get("lastAlertAt");
      const pendingAt = current.get("pendingAt");

      if (lastAlertAt && now - lastAlertAt.toMillis() < cooldownMs) {
        return { allowed: false, reason: "cooldown" };
      }
      if (pendingAt && now - pendingAt.toMillis() < pendingTimeoutMs) {
        return { allowed: false, reason: "pending" };
      }

      transaction.set(alertRef, {
        userId,
        locationId,
        pendingAt: Timestamp.fromMillis(now),
      }, { merge: true });
      return { allowed: true };
    });

    if (!reservation.allowed) {
      return { sent: false, reason: reservation.reason };
    }

    try {
      const port = Number(smtpPort.value());
      if (!Number.isInteger(port) || port < 1 || port > 65535) {
        throw new Error("SMTP_PORT must be a valid TCP port.");
      }
      const transporter = nodemailer.createTransport({
        host: smtpHost.value(),
        port,
        secure: port === 465,
        auth: {
          user: smtpUser.value(),
          pass: smtpPassword.value(),
        },
        connectionTimeout: 10000,
        greetingTimeout: 10000,
        socketTimeout: 15000,
      });

      await transporter.sendMail({
        from: smtpFrom.value(),
        to: email,
        subject: "INCO trusted-location exit alert",
        text:
          `INCO detected that your signed-in device exited the trusted location "${locationName}".\n\n` +
          `This alert is sent at most once every 24 hours for this trusted location.\n` +
          `If this was unexpected, review your device and account security.`,
      });

      await alertRef.set({
        lastAlertAt: Timestamp.fromMillis(Date.now()),
        pendingAt: null,
      }, { merge: true });
      return { sent: true };
    } catch (error) {
      await alertRef.set({ pendingAt: null }, { merge: true });
      console.error("Could not send trusted-location email", error.name);
      throw new HttpsError("unavailable", "The trusted-location email could not be sent.");
    }
  }
);
