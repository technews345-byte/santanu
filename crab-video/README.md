# Crab Tunnel: a code-generated 3D explainer short

A 19.6 second vertical (720×1280) animated short about red crabs migrating to the sea. Everything is generated from code:

- **3D scene** (`scene.html`): Three.js. It has a procedural jungle with leaf-card trees and flowering shrubs, a road, a crab tunnel with funnel fences, a school bus, a pickup truck, rangers with rakes, an excavator, the ocean and clouds.
- **Crabs**: 44,000 instanced crabs. The ones near the camera use a detailed model with jointed walking legs, animated in the vertex shader.
- **Physics** (in `scene.html`, `stepCrabs`): each crab steers toward the sea. A spatial hash handles crab-to-crab collisions. Crabs collide with tree trunks, wheels, people and props. Rake sweeps push crabs aside, and the funnel walls guide crabs into the tunnel.
- **Detailed props** (`props.js`): vehicles built from extruded side profiles with lathe-turned tyres and spoked rims; rangers with a skeleton (hip, knee, ankle, shoulder, elbow), 2-bone IK hands on the rake and a walk cycle; a tracked excavator with linked track shoes and hydraulic rams re-solved between their pivots every frame. Vehicles reflect cube maps baked from the real scene, the lower body panels get red-dust grime, and the tinted glass shows seats and drivers inside.
- **Post-processing**: ambient occlusion (GTAO), bloom, a colour grade and a vignette. Motion blur comes from blending 2 subframes per output frame.
- **Voiceover** (`vo.py`): Kokoro TTS, which runs offline (voice `am_michael`).
- **Captions and audio mix** (`build_av.py`): ASS captions with pop-in animation and highlighted keywords, plus a synth pad and a rustle layer.

## Rebuild

```bash
npm i three@0.170.0                 # next to render.js
# voice lines (needs kokoro-onnx + kokoro-v1.0.onnx / voices-v1.0.bin in tts/)
cd tts && python ../vo.py lines.json && cd ..
python build_av.py                  # -> audio.wav, captions.ass
# render frames (split across workers with START/END; SUB=2 subframes for motion blur)
START=0 END=945 SUB=2 SCENE=scene.html node render.js frames
./assemble.sh                       # -> crab_tunnel_v2.mp4
```

To change the story, edit `tts/lines.json`, the `starts` array in `build_av.py`, and the `shots` array in `scene.html`. Each shot is a camera path made of position and look-at points.
