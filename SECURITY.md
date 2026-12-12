# Security Policy

## Supported Versions

| Version | Supported |
| --- | --- |
| `1.0.x` | Yes |

## Security Architecture Highlights

- **Stateless JWT + Refresh Token Rotation**: Short-lived HMAC-SHA256 access tokens (default 15 minutes) paired with SHA-256-hashed opaque refresh tokens (default 7 days) and replay-theft detection that revokes the token family on reuse.
- **Password & PIN Hashing**: BCrypt with work factor `12` (`BCryptPasswordEncoder(12)`) for user passwords and App Lock PINs.
- **Per-IP Rate Limiting**: Sliding-window rate limiter (`AuthRateLimitFilter`, default `20` requests/minute) guarding `/api/v1/auth/*` endpoints against brute-force and guest-creation abuse.
- **Strict Tenant Isolation**: Every domain entity carries a `user_id` foreign key and queries filter exclusively by the authenticated `SecurityUtils.currentUserId()`.
- **HTTP Hardening**: `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, explicit CORS allow-lists, and production-mode suppression of stack traces, SQL logs, and Swagger UI (`application-prod.yml`).
- **Optional E2E Encrypted Notes**: Transaction notes can be encrypted client-side using Web Crypto PBKDF2 (`100,000` SHA-256 iterations) + `AES-GCM-256` before hitting the API.

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities.

1. Use GitHub's **Private Vulnerability Reporting** ("Security" tab -> "Report a vulnerability") if enabled on the repository, or contact the maintainer directly through their GitHub profile.
2. Include reproduction steps, affected endpoint or component, impact assessment, and any suggested remediation.
3. You can expect an acknowledgment within **48 hours** and a remediation timeline once reproduced.
