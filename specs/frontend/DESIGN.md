# Frontend design

Style reference: [https://www.controlcenter.com/](https://www.controlcenter.com/). Match that site’s color, type, header, and button treatment. Keep this product as one registration page: create an account, sign in, and see the signed-in identity. Do not copy Evernorth trademarks, the Health Services logo, marketing photography, or the public homepage articles.

## 1. Frame

* Full-width header bar in `--tempermint`. Wordmark **Control Center** in white or `--hypermint`.
* Page background `--champagne`. Content sits in a white card, max **40rem**, centered, page padding **1.5rem**.
* One line under the header: “Register or sign in to continue.”
* Auth card, or the signed-in card. Only one card is visible.
* Corners **8px**. No glow.
* Footer bar in `--tempermint` with light text. No extra product links in v1.

## 2. Color and type

Tokens below are the live Control Center palette.

| Token | Value | Use |
| --- | --- | --- |
| `--hypermint` | `#3effc0` | Primary button fill |
| `--tempermint` | `#035c67` | Header, footer, links, focus ring |
| `--tempermint-dark` | `#012529` | Deep heading ink |
| `--darkmint` | `#002f32` | Body text |
| `--champagne` | `#edebe7` | Page |
| `--white` | `#ffffff` | Cards and inputs |
| `--button-ink` | `#00363d` | Text on the hypermint button |
| `--danger` | `#ea565b` | Problem `detail` |
| `--ok` | `#008f83` | Signed-in confirmation |

* All UI type: **Inter**.
* Headlines about **28px**, weight **600**, color `--tempermint-dark`.
* Tagline italic, color `--darkmint`.
* Body **16px**, weight **400**.
* Links color `--tempermint`, weight **500**, underlined.
* Primary button: fill `--hypermint`, text `--button-ink`, weight **500**, radius **8px**, padding about **16px 32px**.
* Inputs height about **3rem**. Focus ring **2px** `--tempermint`.
* Labels sit above inputs. Placeholders are not the only label.

Respect `prefers-reduced-motion`.

## 3. Auth card

* Title: `Create Control Center Account` or `Control Center Sign In`.
* Register shows Full Name, Username, Work Email, and Password.
* Sign in shows Work Email and Password.
* A text switch toggles register and sign in. The switch uses the link style.
* Problem `detail` appears under the fields with `role="alert"`.
* Submit label: `Register Account` or `Sign In`. While the request is in flight the button is disabled and reads `Processing...`.

## 4. Signed-in card

Show `Signed in as` and the `fullName`. Show `email` and `username` as secondary text. One action: `Sign out`.
