# Smart Library (operational copy)

Cognition for the porting loop. The **authoritative** 1.16.5 to 1.20.1 knowledge base lives in
the Automation Architecture vault under `references/`
(`C:\WPAI\AI-Research\AutomationLab\Automation Architecture\references\`). This directory is the
operational projection the Executor cites by id in Work Orders.

## Reference ids

Work Orders cite references as `<doc>#<anchor>`, e.g.:

- `deltas#1-type-renames`
- `deltas#2-registration-backbone`
- `deltas#3-blocks-and-items`
- `deltas#4-capabilities`
- `deltas#5-networking`
- `deltas#6-recipes-tags-loot-data`
- `rendering#shader-based-immediate-draws`
- `rendering#gui`
- `worldgen#the-new-model`
- `integrations#status-per-integration`

(`deltas` = `forge-1.16.5-to-1.20.1-deltas.md`, `rendering` = `rendering-and-gui.md`, etc.)

## The write-back rule (what makes the library *evidence-backed*)

When a Work Order is ACCEPTED, if it used a transform pattern not already catalogued here, add a
note under `transforms/` **with the gate run that proved it works** (the provenance record id).
The library never holds a speculative transform — only ones a green Verification Ladder has
ratified. That is the difference between cognition and guessing.
