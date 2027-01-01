# Translations

Security Shepherd has a language menu with eight languages, but only part of the application can be translated so far, and only part of that has been. In practice, players see a mix of their language and English, and the Admin pages are only in English. This page explains what to expect. To help translate it, see [Translating Security Shepherd](translating.md).

## Choosing a language

The menu at the top right of the platform's pages, including the login page, sets the language: English, Español, Français, Português, Gaeilge, 中文, Hindi (Hinglish) or Русский. Until a player picks one, Security Shepherd uses their browser's language, if it's one of these. The choice lasts until they log out or close the browser.

![The start page in Spanish: the menu headings read Marcador, Lecciones and Desafíos, and the heading Empecemos, while the text below it is still in English](assets/images/player-start-page-spanish.png)

## What can be translated

Text can only be translated once it has been moved out of the code into a translation file. A lot of Security Shepherd's English is still written directly into its pages and servlets, where no translation can reach it.

| Part | Can it be translated? |
| --- | --- |
| Login, registration, setup and start pages, and the menu's headings | Yes, mostly. Some sentences are still in the code. |
| Levels, and their names in the menu | Yes. Available translations are shown in the player's selected language. A few levels have translations, most of them in Chinese. |
| Admin pages | No. None of them use translation files yet. Only the Admin menu's labels can be translated. |
| Messages from the server, such as login errors and the confirmations after an admin action | No. They're in the code. |
| The scoreboard and the error pages | No |

## How much has been translated

The percentages below estimate translation coverage for the platform's `text.properties` file. They count non-empty values that differ from the corresponding English values, rounded to the nearest whole percent. Missing keys and unchanged English values are not counted. Some text may legitimately be identical across languages, so these figures are estimates rather than a measure of translation quality. They don't include the levels or anything that can't be translated yet.

| Language | Code | Translated |
| --- | --- | --- |
| English | `en` | The original |
| Español | `es` | 26% |
| Français | `fr` | 54% |
| Português | `pt` | 57% |
| Gaeilge | `ga` | 37% |
| 中文 | `zh` | 32% |
| Hindi (Hinglish) | `hi` | 19% |
| Русский | `ru` | 100% |

Anything missing from a translation is shown in English.

There's no setting to turn translations off. The `enableTranslations` setting in the database isn't used.

## Helping with translations

There's a lot to do, in two kinds of work: moving the remaining English out of the code into translation files, which needs a developer, and translating the files, which doesn't. [Translating Security Shepherd](translating.md) covers both.
