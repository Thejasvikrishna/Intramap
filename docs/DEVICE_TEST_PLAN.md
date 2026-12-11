# IntraMap device test plan

These features were written and committed but have not been run on a phone. Mark each line pass or fail and note the phone model and Android version. Do not treat anything here as working until it passes.

## 0. Build and unit tests

- [ ] `./gradlew :app:testDebugUnitTest` passes (route, session evaluator, nearest exit, route progress tests).
- [ ] `./gradlew :app:assembleDebug` passes.
- [ ] `./gradlew :app:assembleRelease` passes, and the release APK installs and launches (checks R8 shrinking).

## 1. Core navigation

- [ ] Open a published building, search a place, tap Directions, set start with "I am here".
- [ ] Walk 20 steps along the route. The blue dot moves along the corridor in the right direction.
- [ ] Progress bar, metres left and minutes update as you walk.
- [ ] Re-align fixes the heading after you turn.
- [ ] Step-free toggle changes the route when stairs are on it.
- [ ] Floor change: the confirm-arrival prompt appears and tracking restarts on the new floor.

## 2. Camera and AR

- [ ] Camera guidance: the arrow points along the route when you face the path, and turns as you turn.
- [ ] Scan a mapped sign: the observation is accepted or rejected with a clear message.
- [ ] AR reference scan: the position jumps to the registered sign. Check left and right are not mirrored.

## 3. Convenience features

- [ ] Save a place with the star, close and reopen the app: the chip is still there.
- [ ] Recent places show after starting directions (up to 8).
- [ ] Share opens the share sheet with the place name and floor.
- [ ] Haptic cues are off by default and vibrate on a new instruction when on.

## 4. Display options

- [ ] High contrast on and off, in light and dark system themes. Text stays readable on every screen.
- [ ] Large text on: no screen cuts off buttons or becomes unusable (Tools sheet, place card, dialogs).
- [ ] Both settings survive an app restart.

## 5. Nearest exit

- [ ] With a position estimate, Tools > Route to nearest entrance / exit starts a route to a mapped entrance.
- [ ] The button is disabled with no position estimate.
- [ ] Record whether the chosen entrance is the one a person would actually pick.

## 6. Place reports

- [ ] Report on a place card: type a note, Send, see "Report sent".
- [ ] Turn on airplane mode and send: the error message appears and the note stays in the box.
- [ ] In Map Studio (editor account): Visitor reports lists the note, with the right place and time.
- [ ] Resolved and Dismiss remove the report. A second refresh confirms it is gone.
- [ ] A non-editor account cannot see reports.

## 7. Research logging

- [ ] Tools > Research logging on. Walk a short route and mark ground truth at two known places.
- [ ] Session summary shows the marks, errors, steps, step time and battery.
- [ ] Export research files opens the share sheet. The files open on a computer.
- [ ] A sensor CSV exists per tracking run with columns `t_ns,type,v0,v1,v2,v3`.
- [ ] Logging is off after a fresh install.

## 8. Release checks

- [ ] Sign in as an editor on the release build.
- [ ] Load a map, route, scan a sign and use AR positioning on the release build.
- [ ] Cold start in light and dark mode shows no flash of the wrong theme.

## Known limits to remember while testing

- Position is an estimate from step counting and heading. Expect drift, and weak heading when the phone is in a pocket or swinging.
- The camera arrow is not anchored ARCore Live View.
- Entrance nodes stand in for exits. There is no separate emergency-exit type.
- Research logs hold motion and position data on the phone until you delete them.
