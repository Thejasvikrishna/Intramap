# Research plan

## What is already established

These parts are not novel on their own and should be cited, not claimed:

- Particle-filter map matching to stop dead-reckoning paths crossing walls, for example
  [this smartphone PDR study](https://pmc.ncbi.nlm.nih.gov/articles/PMC6832213/) and
  [MapCraft (IPSN 2014)](https://www.cs.ox.ac.uk/files/6677/MapCraftPublishedIPSN14.pdf), which uses conditional random fields.
- Building maps or calibration data from walking traces:
  [Zee (MobiCom 2012)](https://www.microsoft.com/en-us/research/publication/zee-zero-effort-crowdsourcing-for-indoor-localization),
  [Walkie-Markie (NSDI 2013)](https://www.microsoft.com/en-us/research/?p=167689).

This is a starting list, not a literature review.

## Candidate contribution (to be tested)

> A single walk-through by a building editor, plus sparse visual corrections (signs and AR references),
> gives usable room-level guidance with no radio infrastructure and no prior floor plan.

## Questions and measurements

| Question | Measure |
|---|---|
| How accurate is a walked map? | Edge length and node position error against a tape or laser survey |
| Does corridor constraint help? | Position error: dead reckoning alone vs with particle filter |
| What do visual corrections add? | Error vs distance walked, with and without corrections |
| Is it usable? | Task success, time, wrong turns, false "arrived" messages |

Plan for at least 2 buildings, 8 or more participants of differing height, and 2 or more phone models.
Record raw sensor logs with surveyed checkpoints so every method is replayed on identical data.
Get ethics approval before collecting participant data.

## Method issues to address first

- A particle that cannot move without crossing a corridor boundary currently stays in place and keeps its weight.
  Standard map matching down-weights or removes it. Compare both.
- Fixed step length is the largest visible error source. Compare against per-user or frequency-based estimation.
- Camera correction uses a fixed 2.5 m standard deviation that has not been calibrated.
- The random seed is fixed (42). Report results over many seeds.
