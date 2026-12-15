# Security Policy

## Reporting a vulnerability

Please report security vulnerabilities **privately** to the metasfresh Security Team. Do **not** report them in public issues, pull requests, discussions, forums or social media.

- GitHub: https://github.com/metasfresh/metasfresh/security/advisories/new
- E-mail: security@metasfresh.com

Include the affected branch and commit, steps to reproduce and a proof of concept.

This policy also covers the non-public code we deliver to customers (private extensions and customer-specific customizations). For vulnerabilities there, we inform the affected customers directly instead of publishing a public advisory.

## Supported versions

Security fixes are made on the current development line (`new_dawn_uat`) and ported to the release lines of customers with a support contract. The numbered releases (5.x, the last one published in 2023) are no longer maintained. Please report against the current state of `new_dawn_uat`.

## Rules

- Test only on your own local test installation. Never test systems operated by us or our customers.
- Never access or modify data that isn't yours.
- No denial-of-service, social engineering, phishing or physical attacks.
- AI-assisted reports are welcome only if you have verified the finding yourself. We do not accept automated or unverified submissions.
- Keep the vulnerability private until the advisory is published or the agreed disclosure date has passed.

## In return, we commit to

- not taking legal action against you or filing a criminal complaint for research that follows these rules. We cannot make this promise on behalf of third parties;
- acknowledging your report within 5 working days and giving you a first assessment within 15 working days;
- requesting a CVE ID for confirmed vulnerabilities in the open-source code;
- crediting you by name in the advisory if you wish.

We do not pay bounties.

## Disclosure

We publish a GitHub Security Advisory once a fix is available and supported customers have had time to update, normally within 90 days of your report. If a fix needs more time, we will agree a later date with you, no later than 180 days after your report.
