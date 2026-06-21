export interface DetectedIssue {
  type: string;
  matchedValue: string;
  category: "SECRET" | "PII";
}

// Secret Scanner Regex patterns
const SECRET_PATTERNS = [
  {
    type: "AWS Access Key",
    regex: /\bAKIA[0-9A-Z]{16}\b/g
  },
  {
    type: "Stripe API Key",
    regex: /\bstripe_live_[0-9a-zA-Z]{24,32}\b/g
  },
  {
    type: "OpenAI API Key",
    regex: /\bsk-(?:proj-)?([a-zA-Z0-9]{40,64})\b/g
  },
  {
    type: "GitHub Token",
    regex: /\bghp_[0-9a-zA-Z]{36}\b|\bgithub_pat_[0-9a-zA-Z_]{82}\b/g
  },
  {
    type: "Private Key",
    regex: /-----BEGIN [A-Z ]+ PRIVATE KEY-----[\s\S]*?-----END [A-Z ]+ PRIVATE KEY-----/g
  }
];

// PII Scanner Regex patterns
const PII_PATTERNS = [
  {
    type: "Email Address",
    key: "Email",
    regex: /\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}\b/g,
    redactLabel: "[REDACTED_EMAIL]"
  },
  {
    type: "Phone Number",
    key: "Phone",
    regex: /(?:\+?\d{1,3}[-.\s]?)?\(?\d{3}\)?[-.\s]?\d{3}[-.\s]?\d{4}\b/g,
    redactLabel: "[REDACTED_PHONE]"
  },
  {
    type: "Credit Card",
    key: "Credit Card",
    regex: /\b(?:4[0-9]{12}(?:[0-9]{3})?|[51-55][0-9]{14}|6(?:011|5[0-9][0-9])[0-9]{12}|3[47][0-9]{13}|3(?:0[0-5]|[68][0-9])[0-9]{11}|(?:2131|1800|35\d{3})\d{11})\b/g,
    redactLabel: "[REDACTED_CREDIT_CARD]"
  },
  {
    type: "Aadhar Card",
    key: "Aadhar",
    regex: /\b[2-9][0-9]{3}[- ]?[0-9]{4}[- ]?[0-9]{4}\b/g,
    redactLabel: "[REDACTED_AADHAR_CARD]"
  },
  {
    type: "PAN Card",
    key: "PAN",
    regex: /\b[A-Z]{5}[0-9]{4}[A-Z]{1}\b/g,
    redactLabel: "[REDACTED_PAN_CARD]"
  }
];

export function scanSecrets(text: string): DetectedIssue[] {
  const issues: DetectedIssue[] = [];
  if (!text) return issues;

  for (const pattern of SECRET_PATTERNS) {
    // Reset global index
    pattern.regex.lastIndex = 0;
    let match;
    while ((match = pattern.regex.exec(text)) !== null) {
      issues.push({
        type: pattern.type,
        matchedValue: match[0],
        category: "SECRET"
      });
      // Prevent infinite loop if regex is empty
      if (match[0].length === 0) {
        pattern.regex.lastIndex++;
      }
    }
  }
  return issues;
}

export function scanPii(text: string): { issues: DetectedIssue[]; maskedText: string } {
  const issues: DetectedIssue[] = [];
  let maskedText = text;
  if (!text) return { issues, maskedText };

  for (const pattern of PII_PATTERNS) {
    pattern.regex.lastIndex = 0;
    let match;
    while ((match = pattern.regex.exec(text)) !== null) {
      issues.push({
        type: pattern.type,
        matchedValue: match[0],
        category: "PII"
      });
      if (match[0].length === 0) {
        pattern.regex.lastIndex++;
      }
    }
    // Replace occurrences
    maskedText = maskedText.replace(pattern.regex, pattern.redactLabel);
  }

  return { issues, maskedText };
}
