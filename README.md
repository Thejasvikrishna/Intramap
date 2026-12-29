# IntraMap

Android app for navigating inside large buildings without installed positioning hardware.
Editors map a building by walking it; visitors search for a place and follow a route.

## How it works

1. **Mapping.** An editor walks corridors; step detection and heading give a path, which is reviewed and published as a floor graph.
2. **Routing.** A* / Dijkstra over the graph, with step-free and blocked-path options.
3. **Positioning.** Step-and-heading dead reckoning feeds a particle filter constrained to mapped corridors.
4. **Correction.** The user confirms a start, scans a mapped sign (on-device OCR) or an AR reference image.

## Build

Add `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` to `local.properties`, set up the database
as described in [DEPLOYMENT.md](DEPLOYMENT.md), then run `./gradlew :app:testDebugUnitTest :app:assembleDebug`.

## Known limitations

- Step length is fixed at 0.70 m, so position error grows with distance between corrections.
- Heading is aligned manually at the start of tracking.
- Floor changes are confirmed by the user.
- Accuracy has not been measured in a real building.

See [docs/research-plan.md](docs/research-plan.md) for the evaluation needed before publication.
