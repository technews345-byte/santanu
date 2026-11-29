// Detailed procedural props: vehicles (extruded side profiles), rigged rangers, tracked excavator with live hydraulics.
import * as THREE from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';

// ---------- materials ----------
export const M = {
  glass: new THREE.MeshPhysicalMaterial({ color: 0x1a242c, metalness: .2, roughness: .03, clearcoat: 1, transparent: true, opacity: .58, depthWrite: false }),
  tint: new THREE.MeshPhysicalMaterial({ color: 0x1a2630, metalness: .6, roughness: .08, transparent: true, opacity: .82 }),
  rubber: new THREE.MeshStandardMaterial({ color: 0x151517, roughness: .9 }),
  trim: new THREE.MeshStandardMaterial({ color: 0x1b1c1e, roughness: .55 }),
  chrome: new THREE.MeshStandardMaterial({ color: 0xe8e8e8, roughness: .12, metalness: 1 }),
  alloy: new THREE.MeshStandardMaterial({ color: 0xb9bcc0, roughness: .25, metalness: .95 }),
  steel: new THREE.MeshStandardMaterial({ color: 0x55585c, roughness: .55, metalness: .7 }),
  head: new THREE.MeshStandardMaterial({ color: 0xffffff, emissive: 0xfff3d6, emissiveIntensity: 2.4, roughness: .2 }),
  tail: new THREE.MeshStandardMaterial({ color: 0x8a0d0d, emissive: 0x550000, emissiveIntensity: 1, roughness: .2 }),
  amber: new THREE.MeshStandardMaterial({ color: 0xff9a1a, emissive: 0xa04a00, emissiveIntensity: 1, roughness: .2 }),
  plate: null,
};
export const paint = (c, metal = .35) => {
  const m = new THREE.MeshPhysicalMaterial({ color: c, metalness: metal, roughness: .3, clearcoat: 1, clearcoatRoughness: .05 });
  m.onBeforeCompile = sh => {
    sh.vertexShader = sh.vertexShader.replace('#include <common>', '#include <common>\nvarying vec3 vWp;').replace('#include <worldpos_vertex>', '#include <worldpos_vertex>\nvWp = (modelMatrix * vec4(transformed, 1.)).xyz;');
    sh.fragmentShader = sh.fragmentShader.replace('#include <common>', `#include <common>
      varying vec3 vWp;
      float hsh(vec2 p){ return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
      float vn(vec2 p){ vec2 i = floor(p), f = fract(p); f = f*f*(3.-2.*f); return mix(mix(hsh(i), hsh(i+vec2(1,0)), f.x), mix(hsh(i+vec2(0,1)), hsh(i+vec2(1,1)), f.x), f.y); }`)
      .replace('#include <roughnessmap_fragment>', `#include <roughnessmap_fragment>
      float n = vn(vWp.xz * 3.1 + vWp.y * 7.) * .6 + vn(vWp.xy * 11.) * .4;
      float dirt = (1. - smoothstep(.18, .95 + n * .25, vWp.y)) * .85;
      diffuseColor.rgb = mix(diffuseColor.rgb, vec3(.42, .2, .11) * (.75 + n * .5), dirt);
      roughnessFactor = mix(roughnessFactor, .95, dirt);`)
      .replace('#include <lights_physical_fragment>', `#include <lights_physical_fragment>
      material.clearcoat *= (1. - dirt);`);
  };
  return m;
};
function cnv(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return [c, c.getContext('2d')]; }
function ctex(c) { const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 8; return t; }
{
  const [c, x] = cnv(256, 64); x.fillStyle = '#f2f2ec'; x.fillRect(0, 0, 256, 64); x.strokeStyle = '#222'; x.lineWidth = 4; x.strokeRect(3, 3, 250, 58);
  x.fillStyle = '#1a1a1a'; x.font = 'bold 40px Inter, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('CRB 042', 128, 35);
  M.plate = new THREE.MeshStandardMaterial({ map: ctex(c), roughness: .4 });
}
const shadow = o => { o.traverse(m => { if (m.isMesh) { m.castShadow = true; m.receiveShadow = true; } }); return o; };
const mesh = (g, m, x = 0, y = 0, z = 0, parent) => { const o = new THREE.Mesh(g, m); o.position.set(x, y, z); if (parent) parent.add(o); return o; };
function extrudeSide(points, width, bevel = .06, curveSeg = 6) {
  // points: [x,y] outline in the side (XY) plane; extruded across Z and centred.
  const s = new THREE.Shape(); s.moveTo(points[0][0], points[0][1]);
  for (let i = 1; i < points.length; i++) {
    const p = points[i];
    if (p.length === 4) s.quadraticCurveTo(p[2], p[3], p[0], p[1]); else s.lineTo(p[0], p[1]);
  }
  s.closePath();
  const g = new THREE.ExtrudeGeometry(s, { depth: width - bevel * 2, bevelEnabled: bevel > 0, bevelThickness: bevel, bevelSize: bevel, bevelSegments: 4, curveSegments: curveSeg });
  g.translate(0, 0, -(width - bevel * 2) / 2); g.computeVertexNormals(); return g;
}

// ---------- wheels ----------
export function makeWheel(r, w, rimColor = 0xb9bcc0, spokes = 6) {
  const g = new THREE.Group(); g.userData.wheel = r;
  // tyre: lathe a rounded cross-section around the axle (Z axis)
  const prof = [], rIn = r * .62;
  for (let i = 0; i <= 16; i++) { const a = -Math.PI / 2 + Math.PI * i / 16; prof.push(new THREE.Vector2(r - w * .18 + Math.cos(a) * w * .18, Math.sin(a) * w / 2)); }
  prof.unshift(new THREE.Vector2(rIn, -w / 2)); prof.push(new THREE.Vector2(rIn, w / 2));
  const tyre = new THREE.LatheGeometry(prof, 36); tyre.rotateX(Math.PI / 2);
  mesh(tyre, M.rubber, 0, 0, 0, g);
  // tread blocks
  const tb = [];
  for (let i = 0; i < 28; i++) { const a = i / 28 * Math.PI * 2; const b = new THREE.BoxGeometry(.05 * r / .38, .025, w * .8); b.translate(0, r + .004, 0); b.rotateZ(a); tb.push(b); }
  mesh(mergeGeometries(tb), M.rubber, 0, 0, 0, g);
  const rimM = new THREE.MeshStandardMaterial({ color: rimColor, roughness: .25, metalness: .95 });
  mesh(new THREE.CylinderGeometry(rIn * .8, rIn * .8, .03, 28).rotateX(Math.PI / 2), M.steel, 0, 0, 0, g);
  mesh(new RoundedBoxGeometry(rIn * .35, rIn * .55, .09, 2, .02), new THREE.MeshStandardMaterial({ color: 0xb02020, roughness: .4 }), rIn * .55, rIn * .25, 0, g);
  for (const s of [-1, 1]) {
    const dish = new THREE.CylinderGeometry(rIn * 1.02, rIn * 1.02, .02, 32).rotateX(Math.PI / 2); mesh(dish, M.trim, 0, 0, s * (w / 2 - .03), g);
    const ring = new THREE.TorusGeometry(rIn * .96, .022, 8, 36); mesh(ring, rimM, 0, 0, s * (w / 2 - .01), g);
    const hub = new THREE.CylinderGeometry(rIn * .28, rIn * .3, .05, 20).rotateX(Math.PI / 2); mesh(hub, rimM, 0, 0, s * (w / 2 - .01), g);
    const sp = [];
    for (let k = 0; k < spokes; k++) { const b = new THREE.BoxGeometry(rIn * .75, rIn * .16, .03); b.translate(rIn * .5, 0, 0); b.rotateZ(k / spokes * Math.PI * 2); sp.push(b); }
    mesh(mergeGeometries(sp), rimM, 0, 0, s * (w / 2 - .02), g);
    for (let k = 0; k < 5; k++) { const n = new THREE.CylinderGeometry(.012, .012, .03, 6).rotateX(Math.PI / 2); const a = k / 5 * Math.PI * 2; mesh(n, M.chrome, Math.cos(a) * rIn * .2, Math.sin(a) * rIn * .2, s * (w / 2), g); }
  }
  return g;
}
function addWheels(g, xs, zHalf, r, w, rim) { const out = []; for (const x of xs) for (const s of [-1, 1]) { const wh = makeWheel(r, w, rim); wh.position.set(x, r, s * zHalf); if (s < 0) wh.rotation.y = Math.PI; g.add(wh); out.push(wh); } return out; }
function archLiners(g, xs, r, zHalf, width) {
  for (const x of xs) for (const s of [-1, 1]) {
    const a = new THREE.CylinderGeometry(r + .07, r + .07, width, 24, 1, true, -Math.PI / 2, Math.PI).rotateX(Math.PI / 2);
    const m = mesh(a, M.trim, x, r, s * zHalf, g); m.material = new THREE.MeshStandardMaterial({ color: 0x111111, roughness: .9, side: THREE.DoubleSide });
  }
}
function mirror(g, x, y, z, s, color) {
  const arm = mesh(new THREE.BoxGeometry(.08, .04, .12), color, x, y, z + s * .06, g);
  const head = mesh(new RoundedBoxGeometry(.1, .14, .2, 2, .03), color, x - .02, y + .02, z + s * .17, g);
  mesh(new THREE.PlaneGeometry(.12, .1).rotateY(-Math.PI / 2), M.glass, x - .075, y + .02, z + s * .17, g);
}

// ---------- interiors (seen through tinted glass) ----------
const seatM = new THREE.MeshStandardMaterial({ color: 0x2a2a2c, roughness: .9 });
const skinM = new THREE.MeshStandardMaterial({ color: 0xb07a58, roughness: .7 });
function seat(g, x, y, z) {
  mesh(new RoundedBoxGeometry(.5, .14, .48, 2, .05), seatM, x, y, z, g);
  const back = mesh(new RoundedBoxGeometry(.12, .62, .46, 2, .05), seatM, x - .24, y + .32, z, g); back.rotation.z = .15;
  mesh(new RoundedBoxGeometry(.1, .16, .26, 2, .04), seatM, x - .3, y + .72, z, g);
}
function driver(g, x, y, z, shirt = 0x4a6a8a) {
  mesh(new THREE.CapsuleGeometry(.17, .3, 4, 10), new THREE.MeshStandardMaterial({ color: shirt, roughness: .9 }), x, y + .42, z, g);
  mesh(new THREE.SphereGeometry(.11, 14, 10), skinM, x + .02, y + .86, z, g).scale.set(1, 1.15, .95);
  mesh(new THREE.SphereGeometry(.113, 14, 8, 0, Math.PI * 2, 0, Math.PI / 2.2), seatM, x, y + .9, z, g);
}
function wheelSteer(g, x, y, z, rot = .45) {
  const w = mesh(new THREE.TorusGeometry(.18, .02, 8, 24), seatM, x, y, z, g); w.rotation.y = Math.PI / 2; w.rotation.x = 0; w.rotateOnAxis(new THREE.Vector3(0, 0, 1), 0); w.rotation.z = rot;
  mesh(new THREE.BoxGeometry(.9, .2, 1.5), seatM, x + .35, y - .15, 0, g);  // dashboard
}
function wiper(g, x, y, z, slope) { const w = mesh(new THREE.BoxGeometry(.6, .015, .02), seatM, x, y, z, g); w.rotation.set(0, .5, slope); }
// ---------- sedan (faces +x) ----------
export function makeSedan(color) {
  const g = new THREE.Group(), P = paint(color, color === 0xf4f4f2 ? .05 : .45);
  const W = 1.82, r = .34;
  // lower body side profile with wheel arches
  const body = [[2.32, .36], [1.83, .36], [1.83, .36], [-1.8, .36]];
  const s = new THREE.Shape();
  s.moveTo(2.3, .34); s.lineTo(1.86, .34); s.absarc(1.42, .34, .44, 0, Math.PI, false); s.lineTo(-.98, .34);
  s.absarc(-1.42, .34, .44, 0, Math.PI, false); s.lineTo(-2.28, .34);
  s.quadraticCurveTo(-2.38, .5, -2.36, .74); s.quadraticCurveTo(-2.34, .92, -2.1, .96); s.lineTo(-1.3, 1.0);
  s.lineTo(1.18, 1.0); s.quadraticCurveTo(2.0, .9, 2.28, .82); s.quadraticCurveTo(2.4, .7, 2.38, .5); s.quadraticCurveTo(2.37, .38, 2.3, .34);
  const bg = new THREE.ExtrudeGeometry(s, { depth: W - .16, bevelEnabled: true, bevelThickness: .08, bevelSize: .06, bevelSegments: 5, curveSegments: 20 });
  bg.translate(0, 0, -(W - .16) / 2); bg.computeVertexNormals(); mesh(bg, P, 0, 0, 0, g);
  // greenhouse: tinted glass block narrower than body (tumblehome)
  const gh = extrudeSide([[-1.32, .98], [-.78, 1.4], [.42, 1.42], [1.16, .98]], 1.5, .05); mesh(gh, M.glass, 0, 0, 0, g);
  // roof panel + pillars in body colour
  const roof = extrudeSide([[-.84, 1.36], [-.76, 1.46], [.44, 1.47], [.52, 1.38]], 1.56, .05); mesh(roof, P, 0, 0, 0, g);
  for (const zs of [-1, 1]) {
    const z = zs * .76;
    const pillar = (x0, y0, x1, y1, t) => { const d = Math.hypot(x1 - x0, y1 - y0); const b = mesh(new THREE.BoxGeometry(d, t, .05), P, (x0 + x1) / 2, (y0 + y1) / 2, z, g); b.rotation.z = Math.atan2(y1 - y0, x1 - x0); };
    pillar(1.16, .99, .45, 1.43, .07); pillar(-1.32, .99, -.78, 1.41, .1); pillar(-.15, .99, -.15, 1.44, .07);
    // door seams + handles
    for (const x of [.95, -.15, -1.12]) mesh(new THREE.BoxGeometry(.012, .55, .01), M.trim, x, .7, zs * .92, g);
    for (const x of [.55, -.55]) mesh(new RoundedBoxGeometry(.16, .035, .03, 2, .01), M.chrome, x, .88, zs * .925, g);
    mesh(new THREE.BoxGeometry(3.3, .05, .02), M.trim, 0, .42, zs * .915, g);        // side skirt
    mirror(g, 1.05, 1.0, zs * .9, zs, P);
  }
  // front: grille, lamps, bumper, plate
  mesh(new RoundedBoxGeometry(.06, .2, .9, 2, .03), M.trim, 2.45, .6, 0, g);
  for (let i = 0; i < 3; i++) mesh(new THREE.BoxGeometry(.065, .015, .85), M.chrome, 2.465, .54 + i * .06, 0, g);
  for (const z of [.6, -.6]) { const l = mesh(new RoundedBoxGeometry(.1, .11, .4, 2, .04), M.head, 2.36, .77, z, g); l.rotation.y = z > 0 ? -.3 : .3; mesh(new RoundedBoxGeometry(.1, .025, .3, 1, .01), M.amber, 2.42, .68, z, g); }
  mesh(new RoundedBoxGeometry(.16, .17, 1.9, 3, .06), M.trim, 2.43, .4, 0, g);
  mesh(new THREE.PlaneGeometry(.42, .11).rotateY(Math.PI / 2), M.plate, 2.52, .41, 0, g);
  // rear
  for (const z of [.62, -.62]) mesh(new RoundedBoxGeometry(.08, .12, .4, 2, .03), M.tail, -2.41, .8, z, g);
  mesh(new RoundedBoxGeometry(.16, .17, 1.9, 3, .06), M.trim, -2.42, .42, 0, g);
  seat(g, .1, .62, .38); seat(g, .1, .62, -.38); seat(g, -.95, .62, .38); seat(g, -.95, .62, -.38);
  driver(g, .02, .6, .38); wheelSteer(g, .62, 1.0, .38);
  for (const z of [.35, -.35]) wiper(g, 1.08, 1.03, z, -.55);
  mesh(new THREE.CylinderGeometry(.006, .006, .5), seatM, -.6, 1.7, -.4, g);            // antenna
  archLiners(g, [1.42, -1.42], .34, .78, .3);
  g.userData.wheels = addWheels(g, [1.42, -1.42], .78, r, .24);
  return shadow(g);
}

// ---------- pickup / ute (faces +x) ----------
export function makePickup(color) {
  const g = new THREE.Group(), P = paint(color, .5), W = 1.95, r = .42;
  const s = new THREE.Shape();
  s.moveTo(2.75, .5); s.lineTo(2.2, .5); s.absarc(1.72, .5, .5, 0, Math.PI, false); s.lineTo(-1.15, .5);
  s.absarc(-1.65, .5, .5, 0, Math.PI, false); s.lineTo(-2.7, .5); s.lineTo(-2.72, 1.28); s.lineTo(-.35, 1.28); s.lineTo(-.35, 1.32);
  s.lineTo(1.15, 1.32); s.quadraticCurveTo(2.3, 1.28, 2.72, 1.18); s.quadraticCurveTo(2.82, .9, 2.75, .5);
  const bg = new THREE.ExtrudeGeometry(s, { depth: W - .14, bevelEnabled: true, bevelThickness: .07, bevelSize: .05, bevelSegments: 4, curveSegments: 20 });
  bg.translate(0, 0, -(W - .14) / 2); bg.computeVertexNormals(); mesh(bg, P, 0, 0, 0, g);
  // tray well (dark box sunk into the rear)
  mesh(new THREE.BoxGeometry(2.25, .55, 1.72), M.trim, -1.55, 1.05, 0, g);
  mesh(new THREE.BoxGeometry(2.3, .03, 1.76), new THREE.MeshStandardMaterial({ color: 0x222222, roughness: .95 }), -1.55, .8, 0, g);
  // cab
  const cab = extrudeSide([[-.4, 1.3], [-.36, 2.02], [.55, 2.05], [1.2, 1.32]], 1.8, .07); mesh(cab, P, 0, 0, 0, g);
  const gl = extrudeSide([[-.32, 1.4], [-.3, 1.92], [.5, 1.95], [1.08, 1.4]], 1.84, .02); mesh(gl, M.glass, 0, 0, 0, g);
  mesh(new THREE.BoxGeometry(.06, .55, 1.86), P, .25, 1.67, 0, g);
  // front end: big chrome grille, lamps, bumper, bull bar
  mesh(new RoundedBoxGeometry(.08, .42, 1.3, 2, .04), M.chrome, 2.8, .98, 0, g);
  for (let i = 0; i < 5; i++) mesh(new THREE.BoxGeometry(.09, .03, 1.2), M.trim, 2.81, .84 + i * .07, 0, g);
  for (const z of [.78, -.78]) mesh(new RoundedBoxGeometry(.08, .2, .34, 2, .05), M.head, 2.76, 1.08, z, g);
  mesh(new RoundedBoxGeometry(.22, .26, 2.05, 3, .06), M.chrome, 2.8, .58, 0, g);
  mesh(new THREE.PlaneGeometry(.45, .12).rotateY(Math.PI / 2), M.plate, 2.92, .58, 0, g);
  for (const z of [.82, -.82]) mesh(new RoundedBoxGeometry(.06, .3, .16, 2, .03), M.tail, -2.74, 1.0, z, g);
  mesh(new RoundedBoxGeometry(.2, .2, 2.0, 3, .06), M.chrome, -2.74, .55, 0, g);
  for (const zs of [-1, 1]) {
    mirror(g, 1.0, 1.42, zs * .98, zs, P);
    mesh(new THREE.BoxGeometry(.012, .6, .01), M.trim, -.33, 1.05, zs * 1.0, g);
    mesh(new THREE.BoxGeometry(.012, .6, .01), M.trim, 1.13, 1.05, zs * 1.0, g);
    mesh(new RoundedBoxGeometry(.16, .04, .03, 2, .01), M.chrome, .82, 1.22, zs * 1.0, g);
    mesh(new RoundedBoxGeometry(2.6, .06, .14, 2, .03), M.trim, .1, .42, zs * .98, g);     // side step
  }
  // light bar (ranger vehicle)
  mesh(new RoundedBoxGeometry(.18, .08, 1.2, 2, .03), M.trim, .1, 2.1, 0, g);
  for (const z of [-.4, 0, .4]) mesh(new RoundedBoxGeometry(.1, .07, .3, 2, .03), M.amber, .12, 2.15, z, g);
  seat(g, .5, .95, .42); seat(g, .5, .95, -.42); driver(g, .42, .93, .42, 0x8a7a50); wheelSteer(g, 1.0, 1.42, .42);
  for (const z of [.4, -.4]) wiper(g, 1.13, 1.37, z, -.4);
  // gear in the tray: jerry can + crab barrier panels
  mesh(new RoundedBoxGeometry(.35, .45, .2, 2, .04), new THREE.MeshStandardMaterial({ color: 0x2f6b2f, roughness: .6 }), -2.2, 1.05, .5, g);
  for (let i = 0; i < 3; i++) mesh(new THREE.BoxGeometry(1.6, .02, .7), M.steel, -1.4, .85 + i * .04, -.3, g);
  archLiners(g, [1.72, -1.65], .42, .86, .35);
  g.userData.wheels = addWheels(g, [1.72, -1.65], .86, r, .3, 0x8f9398);
  return shadow(g);
}

// ---------- school bus (faces +x) ----------
export function makeBus() {
  const g = new THREE.Group(), Y = paint(0xf3a512, .15), r = .52;
  // body box with rounded vertical edges
  const L = 9.4, Wd = 2.5;
  mesh(new RoundedBoxGeometry(L, 1.35, Wd, 5, .2), Y, -.4, 1.4, 0, g);                          // lower body
  mesh(new RoundedBoxGeometry(L, .38, Wd, 5, .15), Y, -.4, 3.0, 0, g);                            // roof rail band
  for (let i = 0; i <= 9; i++) for (const zs of [-1, 1]) mesh(new THREE.BoxGeometry(.16, .9, .08), Y, 4.35 - i * .98, 2.45, zs * (Wd / 2 - .04), g); // window pillars
  mesh(new THREE.BoxGeometry(.12, .9, Wd - .1), Y, -5.05, 2.45, 0, g);                            // rear wall
  // conventional nose / hood
  const hood = extrudeSide([[4.3, .75], [5.75, .75], [5.95, .95], [5.95, 1.45], [5.6, 1.62], [4.3, 1.75]], 2.25, .1); mesh(hood, Y, 0, 0, 0, g);
  // grille + lamps + bumper
  mesh(new RoundedBoxGeometry(.06, .62, 1.3, 2, .03), M.trim, 6.02, 1.12, 0, g);
  for (let i = 0; i < 6; i++) mesh(new THREE.BoxGeometry(.07, .03, 1.24), M.chrome, 6.03, .86 + i * .1, 0, g);
  for (const z of [.85, -.85]) { mesh(new THREE.CylinderGeometry(.15, .15, .08, 20).rotateZ(Math.PI / 2), M.chrome, 6.0, 1.25, z, g); mesh(new THREE.CylinderGeometry(.12, .12, .09, 20).rotateZ(Math.PI / 2), M.head, 6.01, 1.25, z, g); }
  mesh(new RoundedBoxGeometry(.3, .3, 2.55, 3, .06), M.trim, 6.05, .7, 0, g);
  mesh(new THREE.PlaneGeometry(.45, .12).rotateY(Math.PI / 2), M.plate, 6.21, .7, 0, g);
  // windscreen (two panes) + roof cap
  for (const z of [.58, -.58]) { const w = mesh(new THREE.BoxGeometry(.05, 1.0, 1.05), M.glass, 4.79, 2.4, z, g); }
  mesh(new THREE.BoxGeometry(.08, 1.05, .1), Y, 4.8, 2.4, 0, g);
  const [c, x] = cnv(512, 80); x.fillStyle = '#f3a512'; x.fillRect(0, 0, 512, 80); x.fillStyle = '#111'; x.font = 'bold 56px Inter, sans-serif'; x.textAlign = 'center'; x.textBaseline = 'middle'; x.fillText('SCHOOL BUS', 256, 44);
  mesh(new THREE.PlaneGeometry(1.7, .27).rotateY(Math.PI / 2), new THREE.MeshStandardMaterial({ map: ctex(c), roughness: .5 }), 4.83, 3.0, 0, g);
  for (const z of [1.05, -1.05]) { mesh(new THREE.SphereGeometry(.1, 12, 8), M.tail, 4.82, 3.02, z * .95, g); mesh(new THREE.SphereGeometry(.1, 12, 8), M.amber, 4.82, 3.02, z * .72, g); }
  // side windows: panes separated by pillars, black rub rails
  for (const zs of [-1, 1]) {
    for (let i = 0; i < 9; i++) mesh(new RoundedBoxGeometry(.82, .72, .04, 2, .04), M.glass, 3.9 - i * .98, 2.45, zs * (Wd / 2 + .005), g);
    for (const y of [.95, 1.4, 1.95]) mesh(new THREE.BoxGeometry(L - .2, .06, .04), M.trim, -.4, y, zs * (Wd / 2 + .01), g);
    mesh(new THREE.BoxGeometry(L - .4, .05, .03), M.trim, -.4, 2.03, zs * (Wd / 2 + .012), g);
    // mirrors on arms
    mesh(new THREE.CylinderGeometry(.02, .02, .7).rotateX(Math.PI / 2), M.trim, 5.0, 2.6, zs * 1.55, g);
    mesh(new RoundedBoxGeometry(.08, .45, .22, 2, .04), M.trim, 5.05, 2.5, zs * 1.9, g);
    mesh(new THREE.SphereGeometry(.12, 12, 8), M.trim, 5.95, 1.95, zs * 1.15, g);
  }
  // entry door (right side, z>0 faces kerb when driving +x on left-hand road; fine either way)
  mesh(new RoundedBoxGeometry(.9, 1.9, .05, 2, .03), M.glass, 4.1, 1.6, -(Wd / 2 + .01), g);
  mesh(new THREE.BoxGeometry(.04, 1.9, .06), M.trim, 4.1, 1.6, -(Wd / 2 + .02), g);
  // stop arm
  const [sc, sx] = cnv(128, 128); sx.fillStyle = '#c4161c'; sx.beginPath(); for (let i = 0; i < 8; i++) { const a = Math.PI / 8 + i * Math.PI / 4; sx.lineTo(64 + Math.cos(a) * 60, 64 + Math.sin(a) * 60); } sx.fill();
  sx.fillStyle = '#fff'; sx.font = 'bold 40px Inter, sans-serif'; sx.textAlign = 'center'; sx.textBaseline = 'middle'; sx.fillText('STOP', 64, 66);
  const stop = mesh(new THREE.CircleGeometry(.24, 8), new THREE.MeshStandardMaterial({ map: ctex(sc), roughness: .4, side: THREE.DoubleSide }), 3.4, 2.0, 1.55, g);
  // roof: white cap + hatches
  mesh(new RoundedBoxGeometry(L - .1, .16, Wd - .1, 3, .07), paint(0xf5f3ec, 0), -.4, 3.18, 0, g);
  for (const x of [1.8, -2.2]) mesh(new RoundedBoxGeometry(.7, .08, .6, 2, .03), M.trim, x, 3.28, 0, g);
  // rear
  mesh(new RoundedBoxGeometry(.3, .3, 2.55, 3, .06), M.trim, -5.15, .72, 0, g);
  for (const z of [.9, -.9]) mesh(new THREE.CylinderGeometry(.12, .12, .08, 16).rotateZ(Math.PI / 2), M.tail, -5.12, 1.2, z, g);
  mesh(new RoundedBoxGeometry(.05, 1.4, .9, 2, .03), M.glass, -5.13, 2.15, 0, g);
  const seatGreen = new THREE.MeshStandardMaterial({ color: 0x2c4a3a, roughness: .85 });
  for (let i = 0; i < 9; i++) for (const z of [.7, -.7]) mesh(new RoundedBoxGeometry(.14, .75, .85, 2, .05), seatGreen, 3.3 - i * .95, 2.05, z, g);
  for (let i = 0; i < 6; i++) { const k = (i * 7) % 9; mesh(new THREE.SphereGeometry(.12, 12, 8), skinM, 3.15 - k * .95, 2.55, (i % 2 ? .75 : -.75), g); }
  driver(g, 4.2, 1.4, .65, 0x3a3a52);
  mesh(new THREE.BoxGeometry(L - .4, .02, Wd - .2), seatM, -.4, 1.35, 0, g);
  for (const z of [.5, -.5]) wiper(g, 4.84, 1.95, z, -1.2);
  archLiners(g, [3.75, -2.9], r, 1.12, .5);
  g.userData.wheels = addWheels(g, [3.75, -2.9], 1.1, r, .42, 0xdddddd);
  return shadow(g);
}

// ---------- rigged ranger ----------
const SKIN = [0xc68a64, 0x9a6444, 0xe0b08a, 0x7a4c32];
export function makeRanger(shirtColor, skinIdx = 0) {
  const shirt = new THREE.MeshStandardMaterial({ color: shirtColor, roughness: .92 });
  const pants = new THREE.MeshStandardMaterial({ color: 0x5a5a3c, roughness: .95 });
  const skin = new THREE.MeshStandardMaterial({ color: SKIN[skinIdx % SKIN.length], roughness: .62 });
  const boot = new THREE.MeshStandardMaterial({ color: 0x3a2618, roughness: .7 });
  const dark = new THREE.MeshStandardMaterial({ color: 0x141210, roughness: .6 });
  const hatM = new THREE.MeshStandardMaterial({ color: 0x8a7650, roughness: .9 });
  const vest = new THREE.MeshStandardMaterial({ color: 0xff7a12, roughness: .7, emissive: 0x401800, emissiveIntensity: .25 });
  const refl = new THREE.MeshStandardMaterial({ color: 0xd8dcd8, roughness: .3, metalness: .5 });
  const g = new THREE.Group();
  const limb = (len, r0, r1, mat, seg = 12) => { const gg = new THREE.Group(); const c = new THREE.CylinderGeometry(r1, r0, len, seg); c.translate(0, -len / 2, 0); mesh(c, mat, 0, 0, 0, gg); mesh(new THREE.SphereGeometry(r0, seg, 8), mat, 0, 0, 0, gg); mesh(new THREE.SphereGeometry(r1, seg, 8), mat, 0, -len, 0, gg); return gg; };
  // legs: hip -> knee -> ankle
  const legs = [];
  for (const s of [-1, 1]) {
    const hip = new THREE.Group(); hip.position.set(0, .93, s * .1); g.add(hip);
    hip.add(limb(.45, .085, .068, pants));
    const knee = new THREE.Group(); knee.position.y = -.45; hip.add(knee);
    knee.add(limb(.42, .066, .05, pants));
    const ankle = new THREE.Group(); ankle.position.y = -.43; knee.add(ankle);
    mesh(new RoundedBoxGeometry(.28, .1, .12, 3, .045), boot, .06, -.03, 0, ankle);
    mesh(new THREE.CylinderGeometry(.06, .058, .12, 12), boot, 0, .04, 0, ankle);
    legs.push({ hip, knee, ankle });
  }
  // pelvis + torso (lathe profile)
  mesh(new RoundedBoxGeometry(.22, .2, .34, 3, .08), pants, 0, .97, 0, g);
  mesh(new THREE.TorusGeometry(.15, .022, 8, 24).rotateX(Math.PI / 2), dark, 0, 1.06, 0, g).scale.set(.75, 1, 1.1);
  const waist = new THREE.Group(); waist.position.y = 1.02; g.add(waist);
  const prof = [[0, 0], [.15, 0], [.16, .1], [.17, .25], [.185, .38], [.18, .46], [.12, .52], [.05, .55], [0, .55]].map(p => new THREE.Vector2(p[0], p[1]));
  const torso = new THREE.LatheGeometry(prof, 20); torso.scale(.72, 1, 1.12);
  mesh(torso, shirt, 0, 0, 0, waist);
  // hi-vis vest with reflective bands
  const vprof = [[.157, .06], [.168, .2], [.19, .38], [.186, .45]].map(p => new THREE.Vector2(p[0], p[1]));
  const vg = new THREE.LatheGeometry(vprof, 20); vg.scale(.75, 1, 1.15); mesh(vg, vest, 0, 0, 0, waist);
  for (const y of [.16, .3]) mesh(new THREE.TorusGeometry(.172 + y * .04, .012, 6, 24).rotateX(Math.PI / 2), refl, 0, y, 0, waist).scale.set(.75, 1, 1.15);
  // neck + head
  mesh(new THREE.CylinderGeometry(.05, .055, .1, 12), skin, 0, .58, 0, waist);
  const head = new THREE.Group(); head.position.y = .72; waist.add(head);
  const hg = new THREE.SphereGeometry(.1, 20, 16); hg.scale(1.05, 1.18, .95); mesh(hg, skin, 0, 0, 0, head);
  mesh(new THREE.ConeGeometry(.018, .05, 8).rotateZ(-Math.PI / 2), skin, .105, -.01, 0, head);            // nose
  for (const s of [-1, 1]) {
    mesh(new THREE.SphereGeometry(.03, 8, 6), skin, -.005, 0, s * .098, head).scale.set(.6, 1, .5);        // ears
    mesh(new THREE.SphereGeometry(.012, 8, 6), dark, .088, .025, s * .035, head);                          // eyes
    mesh(new THREE.BoxGeometry(.012, .008, .035), dark, .095, .05, s * .035, head);                         // brows
  }
  mesh(new THREE.BoxGeometry(.01, .006, .04), new THREE.MeshStandardMaterial({ color: 0x7a3a30 }), .098, -.05, 0, head); // mouth
  mesh(new THREE.SphereGeometry(.104, 16, 10, 0, Math.PI * 2, 0, Math.PI / 2.2), dark, -.01, .02, 0, head);   // hair
  // wide-brim ranger hat
  mesh(new THREE.CylinderGeometry(.26, .27, .015, 32), hatM, 0, .1, 0, head);
  mesh(new THREE.CylinderGeometry(.105, .118, .12, 24), hatM, 0, .165, 0, head);
  mesh(new THREE.CylinderGeometry(.119, .119, .03, 24), dark, 0, .12, 0, head);
  // arms: shoulder -> elbow -> wrist (2-bone IK driven)
  const arms = [];
  for (const s of [-1, 1]) {
    const sh = new THREE.Group(); sh.position.set(0, .47, s * .2); waist.add(sh);
    const up = new THREE.Group(); sh.add(up);
    up.add(limb(.29, .055, .045, shirt));
    mesh(new THREE.CylinderGeometry(.062, .06, .14, 12), shirt, 0, -.06, 0, up);
    const el = new THREE.Group(); el.position.y = -.29; up.add(el);
    el.add(limb(.26, .04, .032, skin));
    const hand = new RoundedBoxGeometry(.08, .1, .05, 2, .02); mesh(hand, skin, 0, -.3, 0, el);
    arms.push({ sh, up, el, s });
  }
  // leaf rake held in both hands
  const rake = new THREE.Group(); waist.add(rake);
  const handleLen = 1.55;
  mesh(new THREE.CylinderGeometry(.016, .016, handleLen, 8).translate(0, -handleLen / 2, 0), new THREE.MeshStandardMaterial({ color: 0xa47a48, roughness: .7 }), 0, 0, 0, rake);
  const fan = []; for (let i = 0; i < 17; i++) { const a = (i / 16 - .5) * 1.2; const t = new THREE.CylinderGeometry(.004, .004, .42, 4); t.translate(0, -.21, 0); t.rotateX(a); t.translate(0, -handleLen, 0); fan.push(t); }
  const fanM = mesh(mergeGeometries(fan), new THREE.MeshStandardMaterial({ color: 0x1e7a32, roughness: .5 }), 0, 0, 0, rake);
  mesh(new THREE.BoxGeometry(.03, .03, .42), new THREE.MeshStandardMaterial({ color: 0x1e7a32 }), 0, -handleLen - .12, 0, rake);
  const rakeHead = new THREE.Object3D(); rakeHead.position.set(0, -handleLen - .38, 0); rake.add(rakeHead);
  g.userData = { legs, waist, arms, rake, rakeHead, head };
  return shadow(g);
}
// 2-bone IK: point the arm chain so the hand reaches `target` (in waist space)
const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _q = new THREE.Quaternion(), DOWN = new THREE.Vector3(0, -1, 0);
function solveArm(arm, target, bendHint) {
  const L1 = .29, L2 = .3;
  _v.copy(target).sub(arm.sh.position); let d = Math.min(_v.length(), L1 + L2 - .001); const dir = _v.normalize();
  const a1 = Math.acos(THREE.MathUtils.clamp((L1 * L1 + d * d - L2 * L2) / (2 * L1 * d), -1, 1));
  _a.copy(dir).cross(bendHint).normalize();
  const upDir = dir.clone().applyAxisAngle(_a, a1);
  arm.up.quaternion.setFromUnitVectors(DOWN, upDir);
  const elbowAng = Math.PI - Math.acos(THREE.MathUtils.clamp((L1 * L1 + L2 * L2 - d * d) / (2 * L1 * L2), -1, 1));
  // bend the forearm about the same axis, expressed in upper-arm local space
  const axisLocal = _a.clone().applyQuaternion(arm.up.quaternion.clone().invert());
  arm.el.quaternion.setFromAxisAngle(axisLocal, -elbowAng);
}
export function animateRanger(r, t, i, walkSpeed) {
  const u = r.userData;
  // walking: stride frequency from speed (step length ~0.55 m)
  const ph = t * (walkSpeed / .55) * Math.PI + i * 1.3;
  u.legs.forEach((l, k) => {
    const p = ph + k * Math.PI, sw = Math.sin(p);
    l.hip.rotation.z = sw * .32;
    l.knee.rotation.z = -Math.max(0, -Math.cos(p)) * .55;
    l.ankle.rotation.z = -l.hip.rotation.z - l.knee.rotation.z;   // keep sole level
  });
  // raking: torso twist + forward lean, rake swept side to side
  const sweep = Math.sin(t * 2.6 + i * 1.7);
  u.waist.rotation.set(0, sweep * .38, -.12);
  u.waist.position.y = 1.02 + Math.abs(Math.sin(ph)) * .015;
  u.rake.position.set(.38, .3, sweep * .04);
  u.rake.rotation.set(sweep * .25, 0, 1.0 + Math.sin(t * 2.6 * 2 + i) * .06);
  u.rake.updateMatrix();
  // hands on the handle (two points along it)
  const hp = (d) => new THREE.Vector3(0, -d, 0).applyMatrix4(u.rake.matrix);
  solveArm(u.arms[1], hp(.08), new THREE.Vector3(0, 0, 1));
  solveArm(u.arms[0], hp(.52), new THREE.Vector3(0, 0, -1));
  u.head.rotation.set(0, -sweep * .2, -.15);
}

// ---------- tracked excavator ----------
export function makeExcavator() {
  const g = new THREE.Group();
  const Y = new THREE.MeshPhysicalMaterial({ color: 0xf2b01c, metalness: .1, roughness: .32, clearcoat: 1, clearcoatRoughness: .06 }), Yd = new THREE.MeshPhysicalMaterial({ color: 0xd99a10, roughness: .5, clearcoat: .4 });
  const blk = new THREE.MeshStandardMaterial({ color: 0x232323, roughness: .7, metalness: .3 });
  const grey = new THREE.MeshStandardMaterial({ color: 0x3a3c3e, roughness: .6, metalness: .4 });
  // undercarriage: track frames, sprockets, idlers, rollers, linked track shoes
  const TL = 4.2, TR = .42;
  for (const s of [-1, 1]) {
    const z = s * 1.25;
    mesh(new RoundedBoxGeometry(TL - .4, .45, .5, 3, .1), Yd, 0, .55, z, g);
    for (const x of [-TL / 2 + TR, TL / 2 - TR]) {
      mesh(new THREE.CylinderGeometry(TR - .06, TR - .06, .5, 20).rotateX(Math.PI / 2), grey, x, TR + .05, z, g);
      mesh(new THREE.CylinderGeometry(.12, .12, .55, 12).rotateX(Math.PI / 2), blk, x, TR + .05, z, g);
    }
    for (let k = 0; k < 6; k++) mesh(new THREE.CylinderGeometry(.11, .11, .4, 12).rotateX(Math.PI / 2), grey, -1.5 + k * .6, .2, z, g);
    // track shoes around a stadium path
    const shoes = [], straight = TL - 2 * TR, per = 2 * straight + 2 * Math.PI * TR, n = 64;
    for (let k = 0; k < n; k++) {
      let d = k / n * per, x, y, a;
      if (d < straight) { x = -straight / 2 + d; y = .05; a = 0; }
      else if ((d -= straight) < Math.PI * TR) { a = d / TR; x = straight / 2 + Math.sin(a) * TR; y = TR + .05 - Math.cos(a) * TR; }
      else if ((d -= Math.PI * TR) < straight) { x = straight / 2 - d; y = 2 * TR + .05; a = Math.PI; }
      else { d -= straight; a = Math.PI + d / TR; x = -straight / 2 + Math.sin(a) * TR; y = TR + .05 - Math.cos(a) * TR; }
      const b = new THREE.BoxGeometry(.19, .07, .62); const gr = new THREE.BoxGeometry(.04, .05, .62).translate(0, -.05, 0);
      const sg = mergeGeometries([b, gr]); sg.rotateZ(a); sg.translate(x, y, 0); shoes.push(sg);
    }
    mesh(mergeGeometries(shoes), blk, 0, 0, z, g);
  }
  mesh(new RoundedBoxGeometry(2.2, .4, 2.0, 3, .1), Yd, 0, .7, 0, g);
  mesh(new THREE.CylinderGeometry(.9, .9, .2, 32), blk, 0, .98, 0, g);
  // upper structure
  const turret = new THREE.Group(); turret.position.y = 1.08; g.add(turret);
  mesh(new RoundedBoxGeometry(3.4, .5, 2.6, 3, .08), Y, -.35, .25, 0, turret);
  const cw = extrudeSide([[-2.3, .1], [-1.5, .1], [-1.5, 1.25], [-2.05, 1.25], [-2.3, 1.0, -2.36, 1.2]], 2.55, .1, 12); mesh(cw, Y, 0, 0, 0, turret);
  mesh(new RoundedBoxGeometry(1.4, .7, 1.4, 3, .08), Y, -.9, .85, -.55, turret);                 // engine hood
  for (let i = 0; i < 6; i++) mesh(new THREE.BoxGeometry(.9, .02, .06), blk, -.9, 1.21, -1.0 + i * .18, turret); // louvres
  mesh(new RoundedBoxGeometry(1.2, .62, .9, 3, .08), Y, .5, .8, -.8, turret);                    // tool box / tank
  mesh(new THREE.CylinderGeometry(.06, .07, .55, 10), grey, -.5, 1.45, -.95, turret);            // exhaust
  mesh(new THREE.CylinderGeometry(.075, .075, .05, 10), blk, -.5, 1.73, -.95, turret);
  // handrails
  const rail = new THREE.MeshStandardMaterial({ color: 0x222222, roughness: .4, metalness: .6 });
  for (const x of [-1.5, -.4, .7]) mesh(new THREE.CylinderGeometry(.02, .02, .35), rail, x, 1.4, -1.25, turret);
  mesh(new THREE.CylinderGeometry(.02, .02, 2.2).rotateZ(Math.PI / 2), rail, -.4, 1.57, -1.25, turret);
  // cab: frame + glass panels + roof + wiper + lights
  const cab = new THREE.Group(); cab.position.set(.55, .5, .72); turret.add(cab);
  mesh(new RoundedBoxGeometry(1.25, 1.65, 1.0, 3, .08), M.tint, 0, .82, 0, cab);
  for (const [x, z] of [[.6, .48], [.6, -.48], [-.6, .48], [-.6, -.48]]) mesh(new THREE.BoxGeometry(.07, 1.65, .07), blk, x, .82, z, cab);
  mesh(new THREE.BoxGeometry(.06, 1.65, .07), blk, 0, .82, .5, cab);
  mesh(new RoundedBoxGeometry(1.35, .1, 1.1, 2, .04), Y, 0, 1.68, 0, cab);
  mesh(new RoundedBoxGeometry(1.3, .3, 1.05, 2, .04), Y, 0, .1, 0, cab);
  mesh(new THREE.BoxGeometry(.02, .5, .02), blk, .63, 1.1, .1, cab).rotation.x = .4;
  for (const z of [.3, -.3]) mesh(new THREE.CylinderGeometry(.06, .07, .08, 12).rotateZ(Math.PI / 2), M.head, .65, 1.6, z, cab);
  const seat = mesh(new RoundedBoxGeometry(.4, .5, .45, 2, .08), blk, -.15, .55, 0, cab);
  mesh(new THREE.CylinderGeometry(.05, .05, .05, 8), M.amber, -.3, 1.76, -.3, cab);             // beacon
  // boom, stick, bucket (extruded side profiles), each on a pivot
  const boomP = new THREE.Group(); boomP.position.set(.95, .55, -.15); turret.add(boomP);
  const boomG = extrudeSide([[0, -.25], [2.4, .05], [2.9, .25, 2.7, .12], [5.6, -.2], [5.75, .05], [5.6, .3], [2.9, .78, 3.2, .7], [.1, .38], [-.2, .05, -.25, .25]], .52, .05, 10);
  mesh(boomG, Y, 0, 0, 0, boomP);
  const stickP = new THREE.Group(); stickP.position.set(5.62, .05, 0); boomP.add(stickP);
  const stickG = extrudeSide([[-.55, .05], [-.4, .42], [.4, .3], [3.0, .1], [3.08, -.05], [2.95, -.16], [.4, -.22]], .42, .04, 8);
  mesh(stickG, Y, 0, 0, 0, stickP);
  const bucketP = new THREE.Group(); bucketP.position.set(3.0, -.03, 0); stickP.add(bucketP);
  const bsh = new THREE.Shape(); bsh.moveTo(0, .15); bsh.lineTo(.25, .25); bsh.quadraticCurveTo(1.15, .2, 1.25, -.55); bsh.lineTo(1.05, -.95); bsh.lineTo(.2, -.55); bsh.closePath();
  const bucketG = new THREE.ExtrudeGeometry(bsh, { depth: 1.0, bevelEnabled: true, bevelThickness: .03, bevelSize: .03, bevelSegments: 2 }); bucketG.translate(0, 0, -.5); bucketG.computeVertexNormals();
  mesh(bucketG, blk, 0, 0, 0, bucketP);
  for (let k = 0; k < 5; k++) mesh(new THREE.ConeGeometry(.05, .2, 6).rotateZ(Math.PI * .85), M.steel, 1.12, -1.0, -.4 + k * .2, bucketP);
  for (const P of [stickP, bucketP]) mesh(new THREE.CylinderGeometry(.09, .09, .6, 14).rotateX(Math.PI / 2), M.steel, 0, 0, 0, P);
  mesh(new THREE.CylinderGeometry(.11, .11, .62, 14).rotateX(Math.PI / 2), M.steel, 0, 0, 0, boomP);
  // hydraulic rams: barrel + chrome rod between two anchor points, solved every frame
  const rams = [];
  function ram(aParent, aPos, bParent, bPos, r) {
    const barrel = new THREE.Mesh(new THREE.CylinderGeometry(r, r, 1, 14).translate(0, .5, 0), Y);
    const rod = new THREE.Mesh(new THREE.CylinderGeometry(r * .55, r * .55, 1, 12).translate(0, .5, 0), M.chrome);
    turret.add(barrel, rod); barrel.castShadow = rod.castShadow = true;
    rams.push({ aParent, aPos: new THREE.Vector3(...aPos), bParent, bPos: new THREE.Vector3(...bPos), barrel, rod });
  }
  for (const z of [-.3, .3]) ram(turret, [1.0, .2, -.15 + z], boomP, [2.5, -.05, z], .09);      // boom lift pair
  ram(boomP, [2.9, .75, 0], stickP, [-.5, .35, 0], .085);                                         // stick
  ram(stickP, [.3, .3, 0], bucketP, [.25, .22, 0], .07);                                          // bucket
  const A = new THREE.Vector3(), B = new THREE.Vector3(), inv = new THREE.Matrix4();
  function updateRams() {
    turret.updateMatrixWorld(true); inv.copy(turret.matrixWorld).invert();
    for (const r of rams) {
      A.copy(r.aPos).applyMatrix4(r.aParent.matrixWorld).applyMatrix4(inv);
      B.copy(r.bPos).applyMatrix4(r.bParent.matrixWorld).applyMatrix4(inv);
      const d = A.distanceTo(B), dir = B.clone().sub(A).normalize();
      _q.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir);
      const bl = Math.max(.6, d * .62);
      r.barrel.position.copy(A); r.barrel.quaternion.copy(_q); r.barrel.scale.set(1, bl, 1);
      r.rod.position.copy(B); r.rod.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir.clone().negate()); r.rod.scale.set(1, d - bl + .25, 1);
    }
  }
  g.userData = { boomP, stickP, bucketP, turret, updateRams };
  return shadow(g);
}
export function animateExcavator(e, t) {
  const u = e.userData, c = t * 1.0;
  // dig cycle: reach out & down, curl bucket, lift, swing, dump
  u.turret.rotation.y = Math.sin(c * .5) * .35;
  u.boomP.rotation.z = .25 + Math.sin(c) * .22;
  u.stickP.rotation.z = -1.35 + Math.sin(c + .9) * .35;
  u.bucketP.rotation.z = -.9 + Math.sin(c + 1.8) * .55;
  u.updateRams();
}
