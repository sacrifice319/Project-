---
name: blender-roblox-modeling
description: Model in the user's open Blender through the Blackmoor bridge (127.0.0.1:9876) and export to Roblox. Use for any Blender modelling, rendering or FBX export work, or when the user asks to connect Blender.
---

# Blender → Roblox modelling

## Connect (once per PC)

In Blender: **Edit → Preferences → Add-ons → arrow at the top right → Install from Disk…**, pick
`scripts/blender_bridge.py` and tick **Blackmoor Bridge**. It then starts with Blender every time.
For one session only: open the file in the Scripting tab and press Run Script.

Roblox Studio (run in a terminal, with Studio's MCP server enabled):

    claude mcp add --transport stdio Roblox_Studio -- "cmd.exe" "/c" "cd /d %LOCALAPPDATA%\Roblox && .\mcp.bat"

## Send code

    & "<this folder>\scripts\bsend.ps1"                  # connection test
    & "<this folder>\scripts\bsend.ps1" -File build.py   # run a file in Blender

If PowerShell blocks scripts: `powershell -ExecutionPolicy Bypass -File ...`. `bsend.py` does the same
with any Python 3. Output and tracebacks are printed; the exit code is 1 on failure. Each call gets a
fresh namespace with `bpy`. Blender is unresponsive while a script runs.

- "No Blender bridge": Blender is closed or the add-on is not ticked.
- "port 9876 is in use" in Blender's console: a second Blender window, or another Blender MCP add-on.
  Close it, or set `BLACKMOOR_BRIDGE_PORT` to the same free port for Blender and the sender.
- Without the bridge: `blender.exe --background --factory-startup --python-exit-code 3 --python build.py`.
  Blender is normally in `C:\Program Files\Blender Foundation\Blender <version>\`.

## Modelling rules

- Models are made in Blender only. Show numbered options (default 5) as renders; the user picks one.
- 1 unit = 1 stud, front = −Y, each model in its own `COL_` collection.
- 0 floating parts: seat parts on the surface by ray cast, sunk slightly. Check before exporting.
- Under 20,000 triangles per part. Roblox gives a MeshPart one colour, so split/merge by material and
  name meshes `Group__Material`.
- Check renders from several angles before exporting.

## Export and import

- FBX: selected meshes, transforms applied, `global_scale=0.01`, `apply_unit_scale=True`,
  `apply_scale_options="FBX_SCALE_ALL"`, `use_mesh_modifiers=True`.
- Uploading creates a permanent asset in the user's account and needs a published place open in Studio.
  If `insert_asset` fails, use `game:GetObjects("rbxassetid://ID")[1]` with retries.
- After import check: part count, scale (FBX can arrive about 28x too big), colours (set them again),
  anchoring, and orientation.
- Afterwards remind the user to use File → Save to Roblox.
