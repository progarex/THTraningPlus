# Body-map source compatibility

This path is retained because generated Android source refers to it.
The cleanup does not regenerate or modify any Android paths.

Source geometry is [body_map/body_map.json](body_map/body_map.json):
200x400 viewport; male/female front/back; neutral shapes followed by fifteen
stable muscle-region IDs. Preserve these IDs, exact path coordinates and
source artwork. Hip flexors have no painted region and remain chip-only.

The app's generated path copy is owned by `core:designsystem`; future geometry
updates should regenerate it from JSON, never hand-edit path coordinates.
Highlight primary/secondary roles from stable movement IDs, deduplicate across
blocks, let primary win, leave unknown movements unknown and provide accessible
legend/chip alternatives to color. Roles are qualitative, not measured activation.

Current product behavior and limits are consolidated in the
[app guide](../docs/APP-GUIDE.md); reconstruction requirements are in the
[Android prompt](../docs/prompts/RECREATE-ANDROID.md).
