# Babel Hunter

Mobile-friendly web hub for exploring the Babel Image Archives.

## Features
- Embeds the Surfing Babel anomaly scanner.
- Opens the official Babelia Universal Slideshow and Image Search.
- Saves Babelia image locations and notes locally in the current browser.

## Deploy
GitHub Actions deploys the root folder to GitHub Pages on every push to `main`. In repository Settings → Pages, set the build and deployment source to **GitHub Actions** if it is not already selected.

## Limits
This project does not perform its own computer-vision classification. The embedded scanner is a separate third-party project and may block iframe embedding; use its open link if that happens. Random scanning cannot practically find a particular real-world photograph in the full image archive.

Deployment trigger: Pages workflow added.
