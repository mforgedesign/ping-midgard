## v1.1.0-community

- Fonts: characters of each provider are read once and shared by all fonts; scrambled-text widths wait until needed.
- "Space" fonts with thousands of characters no longer load in quadratic time.
- Zip index also answers the namespace list; no more hard-coded intermediary names.
- Punchy: parses only the models its mappings name. JourneyMap: unpacks theme icons once per version.

## v1.0.0-community

First public Community release. Index zipped resource packs to avoid repeated scans.
