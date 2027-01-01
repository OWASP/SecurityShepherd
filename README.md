<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/images/brand/svg/logo-on-dark.svg">
    <img src="docs/assets/images/brand/svg/logo-on-light.svg" alt="OWASP Security Shepherd" width="480">
  </picture>
</h1>

[![OWASP Flagship](https://img.shields.io/badge/owasp-flagship%20project-48A646.svg)](https://owasp.org/projects/security-shepherd)
[![Build and Test](https://github.com/OWASP/SecurityShepherd/actions/workflows/test.yml/badge.svg)](https://github.com/OWASP/SecurityShepherd/actions/workflows/test.yml)
[![Docker pulls](https://img.shields.io/docker/pulls/owasp/security-shepherd?color=7A1FB0)](https://hub.docker.com/r/owasp/security-shepherd)
[![License: GPL-3.0](https://img.shields.io/github/license/OWASP/SecurityShepherd?color=7A1FB0)](LICENSE)

The [OWASP Security Shepherd Project](https://owasp.org/projects/security-shepherd) is a web and mobile application security training platform. Security Shepherd has been designed to foster and improve security awareness among a varied skill-set demographic. The aim of this project is to take AppSec novices or experienced engineers and sharpen their penetration testing skill set to security expert status.

![The SQL injection lesson in Security Shepherd: the menu of lessons on the left, and an explanation of the vulnerability with a form to try it on](docs/assets/images/lesson-sql-injection.png)

# Documentation

The documentation is at **https://owasp.github.io/SecurityShepherd/**: how to play, how to run Security Shepherd and an event, and how to contribute.

# Quick start

Check the [prerequisites](CONTRIBUTING.md#how-do-i-setup-my-dev-environment) first. Then build and start Security Shepherd:

```console
git clone https://github.com/OWASP/SecurityShepherd.git
cd SecurityShepherd
# Generate the database scripts that the images need
mvn -Pdocker generate-sources
# Build the images and start the containers
docker compose up -d --build
```

Then open [https://localhost](https://localhost), log in as `admin` with the password `password`, and change the password when asked. [Getting started](https://owasp.github.io/SecurityShepherd/getting-started/) covers the first login and how to open the levels.

This is a quick start for a laptop or a classroom lab, not a production deployment: it uses well-known default passwords and a self-signed certificate. Security Shepherd is deliberately vulnerable, so never expose this setup to the internet. Before other people use it, follow [Deploying into production](https://owasp.github.io/SecurityShepherd/deploying-into-production/). To move an existing installation to 4.0.0, see [Upgrading](https://owasp.github.io/SecurityShepherd/upgrading/).

Pre-built images are published to Docker Hub as [`owasp/security-shepherd`](https://hub.docker.com/r/owasp/security-shepherd), and to GitHub's container registry as [`ghcr.io/owasp/security-shepherd`](https://github.com/OWASP/SecurityShepherd/pkgs/container/security-shepherd). [Verifying the images](https://owasp.github.io/SecurityShepherd/verifying-images/) explains the tags, and how to check the image from each registry.

The 3.1 virtual machine and manual installation packs are still on the [releases page](https://github.com/OWASP/SecurityShepherd/releases), and the [wiki](https://github.com/OWASP/SecurityShepherd/wiki) describes them.

# What can Security Shepherd be used for?

Security Shepherd can be used as a:

* Teaching Tool for All Application Security
* Web Application Pen Testing Training Platform
* Mobile Application Pen Testing Training Platform
* Safe Playground to Practise AppSec Techniques
* Platform to Demonstrate Real Security Risk Examples

# Why choose Security Shepherd?

There are a lot of purposefully vulnerable applications available in the OWASP Project Inventory, and even more across the internet. Why should you use Security Shepherd? Here are a few reasons:

* **Wide Topic Coverage**  
Shepherd includes over eighty [levels](https://owasp.github.io/SecurityShepherd/levels/) across Web and Mobile application security under a single project, most of them based on the OWASP Top 10.
* **Gentle Learning Curve**  
Shepherd is perfect for users completely new to security, with levels increasing in difficulty at a pleasant pace.
* **Layman Write Ups**  
When each security concept is first presented in Shepherd, it is done so in layman terms so that anyone (even beginners) can absorb them.
* **Real World Examples**  
The security risks in Shepherd are real vulnerabilities that have had their exploit impact dampened to protect the application, users, and environment.
* **Highly Customisable**  
Shepherd enables admins to set what levels are available to their users and in what way they are presented (Open Floor, CTF and Tournament layouts).
* **Perfect for Classrooms**  
Many levels give each player a user specific solution key, to prevent students from sharing keys rather than going through the steps required to complete a level.
* **Scoreboard**  
Security Shepherd has a configurable scoreboard to encourage a competitive learning environment. Users that complete levels first, second and third get medals on their scoreboard entry and bonus points.
* **User Management**  
Admins can create and suspend users, segment their students into class groups, and view the progress a class has made to identify struggling participants. Users can also log in through [single sign-on](https://owasp.github.io/SecurityShepherd/single-sign-on/).
* **Configurable Feedback**  
An administrator can enable a feedback process, which must be completed by users before a level is marked as complete.
