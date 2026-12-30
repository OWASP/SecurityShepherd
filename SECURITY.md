# Security Policy

Security Shepherd is vulnerable on purpose: its lessons and challenges contain real security flaws for people to find. The platform around them shouldn't be, so please tell us if you find a vulnerability there.

## Reporting a vulnerability

Report it privately through GitHub: [report a vulnerability](https://github.com/OWASP/SecurityShepherd/security/advisories/new). Please don't open a public issue or pull request for it.

Include:

* The version, image tag or commit you tested
* The steps to reproduce it
* What an attacker could do with it

There are only a few maintainers, so it may take us some time to reply. We'll work on the fix with you in the private report, and publish an advisory that credits you, unless you'd rather we didn't, once the fix is available.

Please test on your own installation, never on one that belongs to someone else.

## What to report

**Do report** vulnerabilities in the platform, such as:

* Login, registration, sessions and single sign-on
* The setup and admin pages
* Result key submission, scoring and the scoreboard
* The Docker images and the release process
* A level that lets a player attack the platform, the server or other players in a way the level doesn't intend

**Don't report** these as vulnerabilities:

* The flaws in the lessons and challenges, in the web application or the Android app. They're the training.
* What the levels marked *(unsafe)* in [the level list](https://owasp.github.io/SecurityShepherd/levels/) do to the server. They're closed by default for that reason.
* The default passwords and self-signed certificate in the quick start. [Deploying into production](https://owasp.github.io/SecurityShepherd/deploying-into-production/) explains what to change.
* Scanner results for the images on their own. [Vulnerability management](https://owasp.github.io/SecurityShepherd/vulnerability-management/) explains how we handle them. If you can show that one affects Security Shepherd, do report it.

If a level is broken, or can't be completed, open a [normal issue](https://github.com/OWASP/SecurityShepherd/issues/new/choose).

## Supported versions

Only the latest release gets security fixes. Until 4.0.0 is released, fixes are made on the `dev` branch only, and 3.1 and earlier don't get them.
