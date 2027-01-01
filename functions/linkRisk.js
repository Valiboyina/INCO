function assessLinkRisk(rawUrl) {
  const trimmed = rawUrl.trim();
  const lower = trimmed.toLowerCase();
  const reasons = [];

  if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
    reasons.push("The link has no valid web protocol.");
  }
  if (lower.startsWith("http://")) {
    reasons.push("The link does not use HTTPS encryption.");
  }
  if (lower.includes("@")) {
    reasons.push("The address contains an unusual '@' character.");
  }
  if (/\b(login|verify|bank|password|wallet)\b/.test(lower)) {
    reasons.push("The link uses an account or payment keyword.");
  }
  if (/https?:\/\/(\d{1,3}\.){3}\d{1,3}/.test(lower)) {
    reasons.push("The link uses an IP address instead of a domain name.");
  }

  let domain = null;
  try {
    domain = new URL(trimmed).hostname;
  } catch {
    reasons.push("Enter a complete URL such as https://example.com.");
  }

  if (!domain && reasons.length === 0) {
    reasons.push("The link does not contain a valid domain.");
  }

  return {
    suspicious: reasons.length > 0,
    verdict: reasons.length > 0 ? "suspicious" : "not suspicious",
    domain,
    reasons,
  };
}

module.exports = { assessLinkRisk };
