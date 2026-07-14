# Security Policy

## Supported Version

Security fixes are applied to the latest release and the current `main` branch.

## Reporting a Vulnerability

Please use the repository's **Security → Report a vulnerability** workflow to open
a private GitHub security advisory. Do not disclose a suspected vulnerability,
credential, bearer token, wallet private key, or database connection string in a
public issue or discussion.

Include the affected version, reproduction steps, expected impact, and any suggested
mitigation. The maintainers will acknowledge a complete report and coordinate a fix
before public disclosure.

## Secrets

A.L.I.C.E. wallet private keys belong only on the user's device. The API accepts
signed transaction material and bearer session tokens; it must never receive or log
a wallet private key. Infrastructure credentials are configured through protected
deployment environment variables and must not be committed to this repository.
