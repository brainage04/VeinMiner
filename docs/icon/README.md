# VeinMiner icon

## The icon

`docs/icon/icon.png` is the current icon. Its SHA-256 is `8418673887b0f338e9fd9b7f636320fc1c83aa900a272d3a8c3c33a661fbdc44`.

## Making the icon

The icon is a headless Blender Cycles render. Its regeneration reads only yaw-plus60-pitch30.py, render_scenes.py, source/approved-base.blend and source/texture-provenance.json. The committed output scene or metadata is kept when the render writes one. Files for rejected candidates, earlier icons, capture harnesses, verification runs and duplicate round-3 copies were removed because this render does not read them.

## Regenerating

```sh
cd docs/icon/provenance && nix shell nixpkgs#blender --command blender --background -noaudio --threads 1 --python yaw-plus60-pitch30.py
```

Compare the regenerated pixels with the committed icon. Blender renders in this repository were run headless on CPU.
