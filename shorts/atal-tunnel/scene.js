// Atal Tunnel short: every frame is a pure function of time, so the renderer can step frame by frame.
// window.setup(timeline) once, then window.renderAt(seconds) per frame.
import * as THREE from 'three';

const W = 1080, H = 1920;
const clamp01 = (x) => Math.max(0, Math.min(1, x));
const lerp = (a, b, t) => a + (b - a) * t;
const smooth = (x) => { x = clamp01(x); return x * x * (3 - 2 * x); };
const easeOut = (x) => 1 - Math.pow(1 - clamp01(x), 3);
const easeInOut = (x) => { x = clamp01(x); return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2; };
const range = (x, a, b) => clamp01((x - a) / (b - a));
const $ = (id) => document.getElementById(id);

// ---------- noise ----------
function hash(x, y) {
  let h = Math.imul(x | 0, 374761393) + Math.imul(y | 0, 668265263);
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  h ^= h >>> 16;
  return (h >>> 0) / 4294967296;
}
function vnoise(x, y) {
  const xi = Math.floor(x), yi = Math.floor(y), xf = x - xi, yf = y - yi;
  const u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
  return lerp(lerp(hash(xi, yi), hash(xi + 1, yi), u), lerp(hash(xi, yi + 1), hash(xi + 1, yi + 1), u), v);
}
function fbm(x, y, oct = 5) {
  let s = 0, a = 0.5, f = 1;
  for (let i = 0; i < oct; i++) { s += a * vnoise(x * f, y * f); f *= 2.03; a *= 0.5; }
  return s;
}
let seedRand = 12345;
const rand = () => ((seedRand = Math.imul(seedRand ^ (seedRand >>> 15), 2246822519) + 1013904223 | 0) >>> 0) / 4294967296;

// ---------- terrain shape (stylised, not to scale) ----------
function heightAt(x, z) {
  const ridge = 98 - 34 * Math.exp(-(x * x) / (2 * 42 * 42));           // a saddle at x = 0: Rohtang Pass
  const across = Math.exp(-(z * z) / (2 * 58 * 58));
  let h = 6 + (ridge - 6) * across;
  h += 48 * (fbm(x * 0.011 + 3.1, z * 0.011 + 7.7) - 0.45) * (0.35 + across) * (0.4 + 0.6 * smooth(Math.abs(x) / 70));
  h += 9 * (fbm(x * 0.045 + 11, z * 0.045 + 5) - 0.5);
  h += 30 * smooth((Math.abs(x) - 120) / 80) * across;                 // taller peaks away from the pass
  return h;
}
const SADDLE = heightAt(0, 0);
const TUNNEL_Y = SADDLE - 30;
function findPortal(sign) {
  for (let z = 0; Math.abs(z) < 200; z += sign * 0.5) if (heightAt(0, z) < TUNNEL_Y + 2) return z;
  return sign * 120;
}
const PORTAL_S = findPortal(1), PORTAL_N = findPortal(-1);

// ---------- globals ----------
let TL = null, renderer, chunks = [];
const scenes = {};

function makeRenderer() {
  renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
  renderer.setPixelRatio(1);
  renderer.setSize(W, H);
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.05;
  renderer.localClippingEnabled = true;
  renderer.setClearColor(0x000000, 0);
  $('stage').insertBefore(renderer.domElement, $('labels'));
}

function rockTexture(tint = [120, 104, 88]) {
  const c = document.createElement('canvas'); c.width = c.height = 512;
  const g = c.getContext('2d'); const img = g.createImageData(512, 512);
  for (let y = 0; y < 512; y++) for (let x = 0; x < 512; x++) {
    const n = fbm(x / 40, y / 40, 6), band = 0.12 * Math.sin(y / 9 + n * 6);
    const v = 0.55 + 0.55 * (n - 0.5) + band, i = (y * 512 + x) * 4;
    img.data[i] = tint[0] * v; img.data[i + 1] = tint[1] * v; img.data[i + 2] = tint[2] * v; img.data[i + 3] = 255;
  }
  g.putImageData(img, 0, 0);
  const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.colorSpace = THREE.SRGBColorSpace;
  return t;
}

// ============ MOUNTAIN SET ============
function buildMountain() {
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(50, W / H, 0.5, 2000);
  const clip = new THREE.Plane(new THREE.Vector3(-1, 0, 0), 1000);

  const hemi = new THREE.HemisphereLight(0xcfe3ff, 0x3b3540, 1.0); scene.add(hemi);
  const sun = new THREE.DirectionalLight(0xfff0dc, 2.2); sun.position.set(140, 180, 90); scene.add(sun);

  // terrain
  const SIZE = 520, SEG = 230;
  const geo = new THREE.PlaneGeometry(SIZE, SIZE, SEG, SEG); geo.rotateX(-Math.PI / 2);
  const pos = geo.attributes.position;
  for (let i = 0; i < pos.count; i++) pos.setY(i, heightAt(pos.getX(i), pos.getZ(i)));
  geo.computeVertexNormals();
  const nrm = geo.attributes.normal;
  const winter = new Float32Array(pos.count * 3), summer = new Float32Array(pos.count * 3);
  const rock = new THREE.Color(0x6e6258), rockDark = new THREE.Color(0x4a4038), snow = new THREE.Color(0xf4f8ff),
    grass = new THREE.Color(0x5d7a3a), soil = new THREE.Color(0x8a7556), tmp = new THREE.Color();
  for (let i = 0; i < pos.count; i++) {
    const x = pos.getX(i), y = pos.getY(i), z = pos.getZ(i), ny = nrm.getY(i);
    const n = fbm(x * 0.05 + 40, z * 0.05 + 9, 3);
    const steep = smooth((0.78 - ny) / 0.2);
    const baseRock = tmp.copy(rockDark).lerp(rock, n);
    // winter: snow almost everywhere except the steepest faces
    const sw = clamp01(1 - steep * 0.85);
    const cw = baseRock.clone().lerp(snow, sw);
    winter.set([cw.r, cw.g, cw.b], i * 3);
    // late spring: snow only on high ground
    const line = 62 + 14 * (n - 0.5);
    const ss = clamp01(smooth((y - line) / 10) * (1 - steep * 0.7));
    const low = grass.clone().lerp(soil, smooth((y - 25) / 25) * 0.8 + n * 0.2);
    const cs = low.lerp(baseRock, steep * 0.8 + smooth((y - 45) / 20) * 0.5).lerp(snow, ss);
    summer.set([cs.r, cs.g, cs.b], i * 3);
  }
  geo.setAttribute('color', new THREE.BufferAttribute(new Float32Array(winter), 3));
  const terrainMat = new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.95, metalness: 0, clippingPlanes: [clip], side: THREE.DoubleSide });
  const terrain = new THREE.Mesh(geo, terrainMat); scene.add(terrain);
  let snowNow = 1;
  function setSnow(s) {
    if (Math.abs(s - snowNow) < 1e-3) return;
    snowNow = s;
    const c = geo.attributes.color.array;
    for (let i = 0; i < c.length; i++) c[i] = lerp(summer[i], winter[i], s);
    geo.attributes.color.needsUpdate = true;
  }

  // road over the pass: switchbacks on both slopes
  const pts = [];
  for (let z = 175; z >= -175; z -= 2.5) {
    const slope = smooth((Math.abs(z) - 12) / 20) * smooth((150 - Math.abs(z)) / 40);
    const x = 26 * Math.sin(z * 0.105) * slope;
    pts.push(new THREE.Vector3(x, 0, z));
  }
  pts.forEach((p) => { p.y = heightAt(p.x, p.z) + 1.1; });
  const roadCurve = new THREE.CatmullRomCurve3(pts);
  const ROAD_SEG = 900, ROAD_RAD = 8;
  const roadGeo = new THREE.TubeGeometry(roadCurve, ROAD_SEG, 1.5, ROAD_RAD, false);
  const roadMat = new THREE.MeshStandardMaterial({ color: 0x2a2a2e, roughness: 0.8, clippingPlanes: [clip] });
  const road = new THREE.Mesh(roadGeo, roadMat); scene.add(road);
  const routeMat = new THREE.MeshBasicMaterial({ color: 0xff3b30, depthTest: false, transparent: true });
  const route = new THREE.Mesh(new THREE.TubeGeometry(roadCurve, ROAD_SEG, 3.2, ROAD_RAD, false), routeMat);
  route.renderOrder = 5; scene.add(route);

  // snow wall blocking the pass
  const wall = new THREE.Mesh(new THREE.BoxGeometry(34, 14, 10), new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 1, clippingPlanes: [clip] }));
  wall.position.set(0, SADDLE + 2, 0); scene.add(wall);

  // village on the Lahaul (north) side
  const village = new THREE.Group();
  const wallM = new THREE.MeshStandardMaterial({ color: 0x8b6a4e, roughness: 0.9, clippingPlanes: [clip] });
  const roofM = new THREE.MeshStandardMaterial({ color: 0xf2f5fa, roughness: 0.9, clippingPlanes: [clip] });
  const winM = new THREE.MeshBasicMaterial({ color: 0xffc46b, clippingPlanes: [clip] });
  seedRand = 7;
  for (let i = 0; i < 26; i++) {
    const x = (rand() - 0.5) * 90, z = -150 - rand() * 40;
    const y = heightAt(x, z), s = 3 + rand() * 2.5;
    const h = new THREE.Mesh(new THREE.BoxGeometry(s * 1.6, s, s * 1.3), wallM); h.position.set(x, y + s / 2, z);
    const r = new THREE.Mesh(new THREE.ConeGeometry(s * 1.25, s * 0.8, 4), roofM); r.position.set(x, y + s + s * 0.4, z); r.rotation.y = Math.PI / 4;
    const w = new THREE.Mesh(new THREE.PlaneGeometry(s * 0.45, s * 0.4), winM); w.position.set(x, y + s * 0.55, z + s * 0.66);
    const w2 = w.clone(); w2.position.z = z - s * 0.66; w2.rotation.y = Math.PI;
    village.add(h, r, w, w2);
  }
  scene.add(village);
  const villageLight = new THREE.PointLight(0xffb060, 0, 140, 1.4); villageLight.position.set(0, 22, -165); scene.add(villageLight);

  // tunnel through the mountain (shown in the cutaway and on the map)
  const tunnelCurve = new THREE.LineCurve3(new THREE.Vector3(0.8, TUNNEL_Y, PORTAL_S), new THREE.Vector3(0.8, TUNNEL_Y, PORTAL_N));
  const T_SEG = 200, T_RAD = 12;
  const tunnelMat = new THREE.MeshBasicMaterial({ color: 0xffb21e, transparent: true, depthTest: false });
  const tunnel = new THREE.Mesh(new THREE.TubeGeometry(tunnelCurve, T_SEG, 3.2, T_RAD, false), tunnelMat);
  tunnel.renderOrder = 6; scene.add(tunnel);
  const glow = new THREE.Mesh(new THREE.TubeGeometry(tunnelCurve, T_SEG, 8, T_RAD, false),
    new THREE.MeshBasicMaterial({ color: 0xffcc55, transparent: true, opacity: 0.25, depthTest: false, blending: THREE.AdditiveBlending }));
  glow.renderOrder = 7; scene.add(glow);

  // cut face of the mountain (rebuilt for the current clip position)
  const CAP_N = 260, capPos = new Float32Array(CAP_N * 2 * 3), capCol = new Float32Array(CAP_N * 2 * 3);
  const capIdx = [];
  for (let i = 0; i < CAP_N - 1; i++) { const a = i * 2; capIdx.push(a, a + 1, a + 2, a + 1, a + 3, a + 2); }
  const capGeo = new THREE.BufferGeometry();
  capGeo.setAttribute('position', new THREE.BufferAttribute(capPos, 3));
  capGeo.setAttribute('color', new THREE.BufferAttribute(capCol, 3));
  capGeo.setIndex(capIdx);
  const capTex = rockTexture();
  const capMat = new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 1, side: THREE.DoubleSide });
  const cap = new THREE.Mesh(capGeo, capMat); scene.add(cap);
  function buildCap(c) {
    for (let i = 0; i < CAP_N; i++) {
      const z = lerp(-255, 255, i / (CAP_N - 1)), top = heightAt(c, z);
      capPos.set([c + 0.05, top, z], i * 6); capPos.set([c + 0.05, -220, z], i * 6 + 3);
      const n = fbm(z * 0.04, top * 0.04 + 3, 3);
      const strata = 0.75 + 0.25 * Math.sin(top * 0.35 + n * 5);
      capCol.set([0.42 * strata, 0.33 * strata, 0.26 * strata], i * 6);
      capCol.set([0.22, 0.17, 0.14], i * 6 + 3);
    }
    capGeo.attributes.position.needsUpdate = true; capGeo.attributes.color.needsUpdate = true;
    capGeo.computeVertexNormals();
  }
  void capTex;

  // north portal and the car that comes out of it in the finale
  const portal = new THREE.Group();
  const facade = new THREE.Mesh(new THREE.BoxGeometry(26, 16, 6), new THREE.MeshStandardMaterial({ color: 0xb8b2a8, roughness: 0.8 }));
  facade.position.set(0, TUNNEL_Y + 6, PORTAL_N - 1);
  const archShape = horseshoe(4.5, 3, 4.5);
  const arch = new THREE.Mesh(new THREE.ShapeGeometry(archShape, 24), new THREE.MeshBasicMaterial({ color: 0x0b0b0e }));
  arch.position.set(0, TUNNEL_Y - 1.9, PORTAL_N - 4.05); arch.rotation.y = Math.PI;
  const sign = new THREE.Mesh(new THREE.BoxGeometry(14, 2.4, 0.5), new THREE.MeshStandardMaterial({ color: 0xf6c200, emissive: 0x332600 }));
  sign.position.set(0, TUNNEL_Y + 11.5, PORTAL_N - 4.2);
  portal.add(facade, arch, sign); scene.add(portal);
  const exitPts = [new THREE.Vector3(0, TUNNEL_Y - 1.4, PORTAL_N - 4)];
  for (let z = PORTAL_N - 10; z > -235; z -= 8) { const x = 6 * Math.sin((z - PORTAL_N) * 0.03); exitPts.push(new THREE.Vector3(x, heightAt(x, z) + 0.5, z)); }
  const exitCurve = new THREE.CatmullRomCurve3(exitPts);
  const exitRoad = ribbon(exitCurve, 240, 3.2, new THREE.MeshStandardMaterial({ color: 0x3a3a3f, roughness: 0.85, side: THREE.DoubleSide, polygonOffset: true, polygonOffsetFactor: -2 }));
  scene.add(exitRoad);
  const car = makeCar(); car.scale.setScalar(1.6); scene.add(car);

  // falling snow
  const N = 7000, sp = new Float32Array(N * 3), seed = new Float32Array(N * 3);
  seedRand = 99;
  for (let i = 0; i < N; i++) seed.set([rand() * 300 - 150, rand() * 140, rand() * 300 - 150], i * 3);
  const snowGeo = new THREE.BufferGeometry(); snowGeo.setAttribute('position', new THREE.BufferAttribute(sp, 3));
  const snowMat = new THREE.PointsMaterial({ color: 0xffffff, size: 1.1, sizeAttenuation: true, transparent: true, opacity: 0.9, depthWrite: false });
  const flakes = new THREE.Points(snowGeo, snowMat); flakes.frustumCulled = false; scene.add(flakes);
  function snowfall(t, center, amount) {
    flakes.visible = amount > 0.01; snowMat.opacity = 0.9 * amount;
    for (let i = 0; i < N; i++) {
      const sx = seed[i * 3], sy = seed[i * 3 + 1], sz = seed[i * 3 + 2];
      const y = ((sy - t * 16) % 140 + 140) % 140;
      sp[i * 3] = center.x + sx + Math.sin(t * 0.9 + sy) * 3 + t * 6;
      sp[i * 3 + 1] = center.y - 40 + y;
      sp[i * 3 + 2] = center.z + sz;
    }
    // wrap horizontally around the camera
    for (let i = 0; i < N; i++) sp[i * 3] = center.x + (((sp[i * 3] - center.x) + 150) % 300 + 300) % 300 - 150;
    snowGeo.attributes.position.needsUpdate = true;
  }

  function state(s) {
    setSnow(s.snow);
    scene.fog = new THREE.Fog(s.fog, s.fogNear, s.fogFar);
    hemi.intensity = s.hemi; sun.intensity = s.sun;
    clip.constant = s.clip ?? 1000;
    const capOn = (s.clip ?? 1000) < 300;
    cap.visible = capOn; if (capOn) buildCap(s.clip);
    const tp = s.tunnel ?? 0;
    tunnel.visible = glow.visible = tp > 0.001;
    const tc = Math.floor(T_SEG * tp) * T_RAD * 6;
    tunnel.geometry.setDrawRange(0, tc); glow.geometry.setDrawRange(0, tc);
    tunnelMat.color.set(s.tunnelColor ?? 0xffb21e);
    glow.material.color.set(s.tunnelColor ?? 0xffcc55);
    const rp = s.route ?? 0;
    route.visible = rp > 0.001; route.geometry.setDrawRange(0, Math.floor(ROAD_SEG * rp) * ROAD_RAD * 6);
    routeMat.opacity = s.routeOpacity ?? 1;
    road.visible = s.road ?? true;
    roadMat.color.set(0x2a2a2e).lerp(new THREE.Color(0xf4f8ff), s.roadSnow ?? 0);
    wall.visible = (s.wall ?? 0) > 0.01; wall.scale.set(1, Math.max(0.01, s.wall ?? 0), 1);
    wall.position.y = SADDLE + 7 * (s.wall ?? 0) - 5;
    villageLight.intensity = s.villageLight ?? 0;
    portal.visible = exitRoad.visible = !!s.portal;
    car.visible = s.car != null;
    if (s.car != null) {
      const p = exitCurve.getPointAt(clamp01(s.car)), q = exitCurve.getPointAt(clamp01(s.car + 0.01));
      car.position.copy(p); car.lookAt(q);
    }
  }

  return { scene, camera, state, snowfall,
    points: { saddle: new THREE.Vector3(0, SADDLE + 14, 0), manali: new THREE.Vector3(0, 30, 165), lahaul: new THREE.Vector3(0, 36, -170),
      portalS: new THREE.Vector3(0.8, TUNNEL_Y, PORTAL_S), portalN: new THREE.Vector3(0.8, TUNNEL_Y, PORTAL_N), leh: new THREE.Vector3(0, 20, -230) } };
}

function ribbon(curve, n, halfW, mat) {
  const pos = [], idx = [], up = new THREE.Vector3(0, 1, 0);
  for (let i = 0; i <= n; i++) {
    const p = curve.getPointAt(i / n), tan = curve.getTangentAt(i / n), side = new THREE.Vector3().crossVectors(tan, up).normalize();
    pos.push(p.x + side.x * halfW, p.y, p.z + side.z * halfW, p.x - side.x * halfW, p.y, p.z - side.z * halfW);
    if (i < n) { const a = i * 2; idx.push(a, a + 2, a + 1, a + 1, a + 2, a + 3); }
  }
  const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3)); g.setIndex(idx); g.computeVertexNormals();
  return new THREE.Mesh(g, mat);
}

function horseshoe(halfW, wallH, r) {
  const s = new THREE.Shape();
  s.moveTo(-halfW, 0); s.lineTo(halfW, 0); s.lineTo(halfW, wallH);
  s.absarc(0, wallH, r, 0, Math.PI, false); s.lineTo(-halfW, 0);
  return s;
}

function makeCar() {
  const g = new THREE.Group();
  const body = new THREE.Mesh(new THREE.BoxGeometry(2, 0.8, 4.2), new THREE.MeshStandardMaterial({ color: 0xd8262b, roughness: 0.35, metalness: 0.4 }));
  body.position.y = 0.75;
  const cabin = new THREE.Mesh(new THREE.BoxGeometry(1.8, 0.7, 2.2), new THREE.MeshStandardMaterial({ color: 0x1b2430, roughness: 0.2, metalness: 0.6 }));
  cabin.position.set(0, 1.45, -0.2);
  g.add(body, cabin);
  const wheelG = new THREE.CylinderGeometry(0.38, 0.38, 0.3, 14), wheelM = new THREE.MeshStandardMaterial({ color: 0x111111 });
  for (const [x, z] of [[-1, 1.35], [1, 1.35], [-1, -1.35], [1, -1.35]]) {
    const w = new THREE.Mesh(wheelG, wheelM); w.rotation.z = Math.PI / 2; w.position.set(x, 0.38, z); g.add(w);
  }
  const head = new THREE.MeshBasicMaterial({ color: 0xfff6d8 }), tail = new THREE.MeshBasicMaterial({ color: 0xff2020 });
  for (const x of [-0.7, 0.7]) {
    const h = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.18, 0.05), head); h.position.set(x, 0.85, 2.11); g.add(h);
    const t = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.18, 0.05), tail); t.position.set(x, 0.85, -2.11); g.add(t);
  }
  g.userData.tail = tail;
  return g;
}

// ============ TUNNEL INTERIOR ============
function buildTunnel() {
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(62, W / H, 0.1, 600);
  const L = 900;
  scene.fog = new THREE.Fog(0x0c1014, 30, 240);
  scene.add(new THREE.HemisphereLight(0x9fb4c8, 0x202020, 0.55));
  const lamp = new THREE.PointLight(0xffe2b0, 16, 60, 1.4); scene.add(lamp);
  const lamp2 = new THREE.PointLight(0xffe2b0, 11, 55, 1.4); scene.add(lamp2);

  const shell = new THREE.Mesh(new THREE.ExtrudeGeometry(horseshoe(5.5, 3.6, 5.5), { depth: L, bevelEnabled: false, curveSegments: 28 }),
    new THREE.MeshStandardMaterial({ color: 0xa3a39c, roughness: 0.92, side: THREE.BackSide }));
  scene.add(shell);
  const deck = new THREE.Mesh(new THREE.PlaneGeometry(8.4, L), new THREE.MeshStandardMaterial({ color: 0x26262a, roughness: 0.85 }));
  deck.rotation.x = -Math.PI / 2; deck.position.set(0, 1.0, L / 2); scene.add(deck);
  for (const x of [-4.9, 4.9]) {
    const walk = new THREE.Mesh(new THREE.BoxGeometry(1.2, 1.3, L), new THREE.MeshStandardMaterial({ color: 0x8d8b85, roughness: 0.9 }));
    walk.position.set(x, 0.65, L / 2); scene.add(walk);
  }
  const inst = (geo, mat, n, place) => {
    const m = new THREE.InstancedMesh(geo, mat, n), o = new THREE.Object3D();
    for (let i = 0; i < n; i++) { place(o, i); o.updateMatrix(); m.setMatrixAt(i, o.matrix); }
    scene.add(m); return m;
  };
  inst(new THREE.PlaneGeometry(0.18, 3), new THREE.MeshBasicMaterial({ color: 0xf2c200 }), Math.floor(L / 9),
    (o, i) => { o.rotation.set(-Math.PI / 2, 0, 0); o.position.set(0, 1.02, i * 9 + 2); });
  inst(new THREE.BoxGeometry(0.5, 0.1, 2.2), new THREE.MeshBasicMaterial({ color: 0xffe9b8 }), Math.floor(L / 10),
    (o, i) => { o.position.set(0, 9.0, i * 10 + 4); });
  for (const x of [-5.35, 5.35]) inst(new THREE.BoxGeometry(0.08, 0.12, 1.4), new THREE.MeshBasicMaterial({ color: 0x8fd3ff }), Math.floor(L / 10),
    (o, i) => { o.position.set(x, 3.0, i * 10 + 8); });

  // safety equipment: phones every 15 units and hydrants every 6 (150 m : 60 m)
  const phoneMat = new THREE.MeshStandardMaterial({ color: 0xff7a00, emissive: 0xff7a00, emissiveIntensity: 0.25, roughness: 0.5 });
  const hydMat = new THREE.MeshStandardMaterial({ color: 0xd40f0f, emissive: 0xff1a1a, emissiveIntensity: 0.25, roughness: 0.4 });
  const phones = inst(new THREE.BoxGeometry(0.25, 1.1, 0.8), phoneMat, Math.floor(L / 15), (o, i) => { o.position.set(5.3, 2.2, i * 15 + 7); });
  const hyd = inst(new THREE.CylinderGeometry(0.22, 0.22, 0.9, 12), hydMat, Math.floor(L / 6), (o, i) => { o.position.set(-5.2, 1.75, i * 6 + 3); });
  void phones; void hyd;

  const exitMat = new THREE.MeshBasicMaterial({ color: 0xffffff, fog: false, side: THREE.DoubleSide });
  const exit = new THREE.Mesh(new THREE.ShapeGeometry(horseshoe(5.5, 3.6, 5.5), 24), exitMat);
  exit.position.set(0, 0, L - 0.5); scene.add(exit);

  const car = makeCar(); scene.add(car);

  function state(s, t) {
    camera.position.set(Math.sin(t * 0.7) * 0.25 + (s.camX ?? 0), s.camY ?? 4.2, s.z);
    camera.lookAt(s.lookX ?? 0, s.lookY ?? 4.0, s.z + 30);
    lamp.position.set(0, 7.5, s.z + 12); lamp2.position.set(0, 7.5, s.z + 32);
    phoneMat.emissiveIntensity = s.phoneGlow ?? 0.25;
    hydMat.emissiveIntensity = s.hydGlow ?? 0.25;
    scene.fog.far = s.fogFar ?? 240;
    scene.fog.color.set(s.fogColor ?? 0x0c1014);
    car.visible = s.car != null;
    if (s.car != null) {
      car.position.set(-2.1, 1.0, s.car); car.userData.tail.color.set(0xff2020);
    }
  }
  return { scene, camera, state, L };
}

// ============ CROSS-SECTION ============
function buildSection() {
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(42, W / H, 0.1, 500);
  scene.fog = new THREE.Fog(0x0d0f12, 40, 140);
  scene.add(new THREE.HemisphereLight(0xdfe8ff, 0x302820, 0.9));
  const key = new THREE.DirectionalLight(0xffffff, 1.6); key.position.set(10, 20, 30); scene.add(key);

  const shape = horseshoe(5.5, 3.6, 5.5);
  // rock face with the tunnel hole
  const face = new THREE.Shape(); face.moveTo(-40, -30); face.lineTo(40, -30); face.lineTo(40, 45); face.lineTo(-40, 45); face.lineTo(-40, -30);
  face.holes.push(new THREE.Path(shape.getPoints(32).reverse()));
  const tex = rockTexture([128, 110, 92]); tex.repeat.set(0.05, 0.05);
  const rockFace = new THREE.Mesh(new THREE.ShapeGeometry(face, 32), new THREE.MeshStandardMaterial({ map: tex, roughness: 1 }));
  scene.add(rockFace);
  const shell = new THREE.Mesh(new THREE.ExtrudeGeometry(shape, { depth: 90, bevelEnabled: false, curveSegments: 28 }),
    new THREE.MeshStandardMaterial({ color: 0xa3a39c, roughness: 0.9, side: THREE.BackSide }));
  shell.position.z = -90; scene.add(shell);
  // concrete under the road deck, with the escape passage cut out of it
  const DECK = 2.6, EW = 1.8, EH = 2.25;
  const sub = new THREE.Shape(); sub.moveTo(-5.5, 0); sub.lineTo(5.5, 0); sub.lineTo(5.5, DECK); sub.lineTo(-5.5, DECK); sub.lineTo(-5.5, 0);
  sub.holes.push(new THREE.Path([new THREE.Vector2(-EW, 0.0), new THREE.Vector2(-EW, EH), new THREE.Vector2(EW, EH), new THREE.Vector2(EW, 0.0)]));
  const subMesh = new THREE.Mesh(new THREE.ExtrudeGeometry(sub, { depth: 90, bevelEnabled: false }), new THREE.MeshStandardMaterial({ color: 0x8e8c86, roughness: 0.9 }));
  subMesh.position.z = -90; scene.add(subMesh);
  const deckTop = new THREE.Mesh(new THREE.PlaneGeometry(8.6, 90), new THREE.MeshStandardMaterial({ color: 0x26262a, roughness: 0.85 }));
  deckTop.rotation.x = -Math.PI / 2; deckTop.position.set(0, DECK + 0.01, -45); scene.add(deckTop);
  // escape passage lining and green guide lights
  const passage = new THREE.Mesh(new THREE.BoxGeometry(EW * 2 - 0.02, EH - 0.02, 90), new THREE.MeshStandardMaterial({ color: 0xc9d8cf, roughness: 0.8, side: THREE.BackSide }));
  passage.position.set(0, EH / 2, -45); scene.add(passage);
  const green = new THREE.MeshBasicMaterial({ color: 0x2bff88 });
  for (let z = -2; z > -90; z -= 4) {
    const l = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.1, 1.2), green); l.position.set(EW - 0.05, 0.25, z); scene.add(l);
    const r = l.clone(); r.position.x = -EW + 0.05; scene.add(r);
  }
  const plight = new THREE.PointLight(0xd8ffe8, 3.5, 14, 1.6); plight.position.set(0, 1.5, -6); scene.add(plight);
  const plight2 = new THREE.PointLight(0xd8ffe8, 5, 14, 1.6); plight2.position.set(0, 1.5, -20); scene.add(plight2);
  const exitGlow = new THREE.Mesh(new THREE.PlaneGeometry(EW * 2, EH), new THREE.MeshBasicMaterial({ color: 0xffffff }));
  exitGlow.position.set(0, EH / 2, -60); scene.add(exitGlow);
  const exitSign = new THREE.Mesh(new THREE.PlaneGeometry(1.4, 0.45), new THREE.MeshBasicMaterial({ color: 0x14c45a }));
  exitSign.position.set(0, EH - 0.35, -59.9); scene.add(exitSign);
  const outline = new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints([
    new THREE.Vector3(-EW, 0, 0.06), new THREE.Vector3(-EW, EH, 0.06), new THREE.Vector3(EW, EH, 0.06), new THREE.Vector3(EW, 0, 0.06)]),
    new THREE.LineBasicMaterial({ color: 0x2bff88 }));
  scene.add(outline);
  const ring = new THREE.Mesh(new THREE.RingGeometry(0.1, 1, 4, 1), new THREE.MeshBasicMaterial({ color: 0x2bff88, transparent: true, side: THREE.DoubleSide }));
  scene.add(ring);
  // people walking out through the passage
  const people = [];
  const pm = new THREE.MeshStandardMaterial({ color: 0xff8a1f, emissive: 0x2a1400, roughness: 0.6 });
  for (let i = 0; i < 6; i++) { const p = new THREE.Mesh(new THREE.CapsuleGeometry(0.2, 0.75, 4, 10), pm); scene.add(p); people.push(p); }
  // a stopped car on the main road with hazard lights
  const car = makeCar(); car.position.set(-1.6, DECK, -14); scene.add(car);

  function state(s, t) {
    camera.position.copy(s.cam); camera.lookAt(s.look);
    const pulse = 0.5 + 0.5 * Math.sin(t * 7);
    green.color.setHSL(0.41, 1, 0.45 + 0.2 * pulse * (s.hot ?? 0));
    outline.visible = (s.hot ?? 0) > 0.05;
    const k = 1 + 0.25 * pulse;
    ring.visible = (s.hot ?? 0) > 0.05;
    ring.scale.set(EW * 1.25 * k, EH * 0.75 * k, 1); ring.position.set(0, EH / 2, 0.07); ring.rotation.z = Math.PI / 4;
    ring.material.opacity = 0.35 * (s.hot ?? 0) * (1 - pulse * 0.5);
    people.forEach((p, i) => {
      const walk = (s.walk ?? 0);
      p.visible = walk > 0;
      p.position.set((i % 2 ? 0.5 : -0.5), 0.6, -9 - i * 3 - walk * 16);
    });
    car.userData.tail.color.set(Math.sin(t * 9) > 0 ? 0xffa000 : 0x331a00);
  }
  return { scene, camera, state, EW, EH, DECK };
}

// ============ timeline helpers ============
function sceneSpans() {
  const L = TL.lines;
  return L.map((l, i) => ({ name: l.scene, line: l, start: i === 0 ? 0 : l.start - 0.12, end: i + 1 < L.length ? L[i + 1].start - 0.12 : TL.duration }));
}

function buildChunks() {
  chunks = [];
  for (const line of TL.lines) {
    const words = line.caption.split(/\s+/);
    const weights = words.map((w) => w.replace(/[^\p{L}\p{N}]/gu, '').length + 2);
    const total = weights.reduce((a, b) => a + b, 0), dur = line.end - line.start;
    let acc = 0; const timed = words.map((w, i) => { const s = line.start + (acc / total) * dur; acc += weights[i]; return { w, s, e: line.start + (acc / total) * dur }; });
    for (let i = 0; i < timed.length; i += 3) {
      const g = timed.slice(i, i + 3);
      chunks.push({ words: g, start: g[0].s, end: i + 3 < timed.length ? timed[i + 3].s : line.end + 0.15 });
    }
  }
}

function setCaption(t) {
  const c = chunks.find((k) => t >= k.start && t < k.end);
  const el = $('caption');
  if (!c) { el.innerHTML = ''; return; }
  const pop = easeOut((t - c.start) / 0.12);
  el.style.transform = `scale(${0.88 + 0.12 * pop})`;
  el.innerHTML = c.words.map((w) => `<span class="w ${t >= w.s && t < w.e + 0.05 ? 'on' : ''}">${w.w}</span>`).join(' ');
}

function text(id, html, a, scale = 1) {
  const el = $(id); el.innerHTML = html;
  if (id === 'big') { const n = html.length; el.style.fontSize = (n > 12 ? 104 : n > 8 ? 132 : 170) + 'px'; } el.style.opacity = a; el.style.transform = `scale(${scale})`;
}

const labelPool = [];
function labels(list, camera) {
  const root = $('labels');
  while (labelPool.length < list.length) { const d = document.createElement('div'); d.className = 'label'; root.appendChild(d); labelPool.push(d); }
  labelPool.forEach((d, i) => {
    const l = list[i];
    if (!l || l.a <= 0.01) { d.style.display = 'none'; return; }
    const v = l.p.clone().project(camera);
    if (v.z > 1) { d.style.display = 'none'; return; }
    d.style.display = 'block'; d.className = 'label ' + (l.cls || '');
    d.textContent = l.text; d.style.opacity = l.a;
    d.style.left = ((v.x + 1) / 2 * W + (l.dx || 0)) + 'px'; d.style.top = ((1 - v.y) / 2 * H + (l.dy || 0)) + 'px';
  });
}

function sky(css) { $('sky').style.background = css; }

// ============ per-scene direction ============
const SKY_STORM = 'linear-gradient(#3c4553, #6c7685 55%, #8792a0)';
const SKY_CLEAR = 'linear-gradient(#2f7fd6, #8cc2f0 55%, #dcecf7)';
const SKY_DUSK = 'linear-gradient(#1d2536, #45526b 55%, #8792a6)';

function direct(span, t) {
  const sec = t - span.start, u = sec / (span.end - span.start);
  const M = scenes.mountain, T = scenes.tunnel, S = scenes.section, cam = M.camera;
  const big = { html: '', a: 0, s: 1 }, sub = { html: '', a: 0 }, badge = { html: '', a: 0 };
  let lab = [], view = null;
  $('tricolor').style.opacity = 0; $('follow').style.opacity = 0;

  switch (span.name) {
    case 'hook': {
      sky(SKY_STORM);
      M.state({ snow: 1, fog: 0x8792a0, fogNear: 60, fogFar: 330, hemi: 0.6, sun: 1.1, villageLight: 260, wall: 0, roadSnow: 0.85 });
      cam.up.set(0, 1, 0);
      cam.position.set(lerp(-10, 6, u), lerp(46, 40, u), lerp(-300, -270, easeInOut(u)));
      cam.lookAt(0, 34, -90);
      M.snowfall(t, cam.position, 1);
      big.html = '6 MAHINE'; big.a = range(u, 0.12, 0.2) * (1 - range(u, 0.8, 0.86)); big.s = 0.9 + 0.1 * easeOut(range(u, 0.12, 0.25));
      sub.html = 'duniya se kata hua'; sub.a = range(u, 0.3, 0.38) * (1 - range(u, 0.8, 0.86));
      if (u > 0.86) { big.html = 'KYUN?'; big.a = 1; big.s = 0.8 + 0.2 * easeOut(range(u, 0.86, 0.93)); }
      lab = [{ p: M.points.lahaul, text: 'LAHAUL', a: range(u, 0.35, 0.45), dy: -60 }];
      view = M; break;
    }
    case 'pass': {
      sky(SKY_STORM);
      const snowing = range(u, 0.45, 0.95);
      M.state({ snow: 1, fog: 0x8792a0, fogNear: 200, fogFar: 760, hemi: 0.6, sun: 1.6, villageLight: 120,
        roadSnow: snowing, wall: easeOut(range(u, 0.6, 0.85)), route: 0 });
      cam.up.set(0, 1, 0);
      cam.position.set(lerp(-70, -40, easeInOut(u)), lerp(230, 185, easeInOut(u)), lerp(330, 285, easeInOut(u)));
      cam.lookAt(0, 30, lerp(-30, -15, u));
      M.snowfall(t, new THREE.Vector3(0, 60, 0), snowing * 0.8);
      lab = [
        { p: M.points.manali, text: 'MANALI', a: range(u, 0.05, 0.15) },
        { p: M.points.lahaul, text: 'LAHAUL', a: range(u, 0.12, 0.22), dy: -62 },
        { p: M.points.saddle, text: 'ROHTANG PASS', a: range(u, 0.25, 0.35), cls: u > 0.62 ? 'hot' : '', dy: -40 },
      ];
      if (u > 0.62) { big.html = 'RAASTA BAND'; big.a = range(u, 0.62, 0.7); big.s = 0.85 + 0.15 * easeOut(range(u, 0.62, 0.75)); }
      view = M; break;
    }
    case 'cutaway': {
      sky(SKY_DUSK);
      const slice = easeInOut(range(u, 0.02, 0.32));
      M.state({ snow: 1, fog: 0x45526b, fogNear: 200, fogFar: 900, hemi: 0.95, sun: 1.4, clip: lerp(85, 0, slice), wall: 1, roadSnow: 1,
        tunnel: easeInOut(range(u, 0.48, 0.9)) });
      cam.up.set(0, 1, 0);
      const dive = easeInOut(range(u, 0.9, 1.0));
      const p0 = new THREE.Vector3(430, 95, 5), p1 = new THREE.Vector3(30, TUNNEL_Y + 2, PORTAL_S + 30);
      cam.position.lerpVectors(p0, p1, dive);
      const l0 = new THREE.Vector3(0, 52, 5), l1 = new THREE.Vector3(0.8, TUNNEL_Y, PORTAL_S - 10);
      cam.lookAt(new THREE.Vector3().lerpVectors(l0, l1, dive));
      cam.fov = lerp(40, 50, dive); cam.updateProjectionMatrix();
      M.snowfall(t, cam.position, 0);
      lab = [
        { p: M.points.saddle, text: 'UPAR SE NAHI', a: range(u, 0.12, 0.2) * (1 - range(u, 0.45, 0.5)), dy: -70, cls: 'hot' },
        { p: new THREE.Vector3(0.8, TUNNEL_Y, 0), text: 'ANDAR SE', a: range(u, 0.58, 0.66) * (1 - range(u, 0.9, 0.93)), dy: 90, cls: 'hot' },
      ];
      view = M; break;
    }
    case 'inside': {
      sky('#000');
      const z = 10 + 260 * Math.pow(clamp01(u), 1.35);
      T.state({ z, phoneGlow: 0.25, hydGlow: 0.25 }, t);
      big.html = 'ATAL TUNNEL'; big.a = range(u, 0.02, 0.1); big.s = 0.85 + 0.15 * easeOut(range(u, 0.02, 0.15));
      const km = (9.02 * easeOut(range(u, 0.3, 0.6))).toFixed(2);
      sub.html = `${km} km lambi`; sub.a = range(u, 0.28, 0.33);
      badge.html = '3,000 m oonchaai'; badge.a = range(u, 0.66, 0.74);
      view = T; break;
    }
    case 'section': {
      sky('#0d0f12');
      const swing = easeInOut(range(u, 0.32, 0.66));
      const cam0 = new THREE.Vector3(0, 5.2, 26), cam1 = new THREE.Vector3(0, 1.25, -1.5);
      const look0 = new THREE.Vector3(0, 4.6, 0), look1 = new THREE.Vector3(0, 1.0, -30);
      S.state({ cam: new THREE.Vector3().lerpVectors(cam0, cam1, swing), look: new THREE.Vector3().lerpVectors(look0, look1, swing),
        hot: range(u, 0.2, 0.3), walk: range(u, 0.6, 1.0) }, t);
      big.html = 'RAAZ'; big.a = range(u, 0.0, 0.05) * (1 - range(u, 0.2, 0.25));
      lab = [
        { p: new THREE.Vector3(0, 7.5, 0), text: 'MAIN SADAK', a: range(u, 0.12, 0.18) * (1 - range(u, 0.5, 0.56)) },
        { p: new THREE.Vector3(0, -1.1, 0), text: 'EMERGENCY SURANG', a: range(u, 0.24, 0.3) * (1 - range(u, 0.55, 0.6)), cls: 'green' },
        { p: new THREE.Vector3(0, 1.9, -59), text: 'EXIT', a: range(u, 0.7, 0.78), cls: 'green', dy: -80 },
      ];
      view = S; break;
    }
    case 'safety': {
      sky('#000');
      const z = 300 + 70 * u;
      const phone = range(u, 0.02, 0.1) * (1 - range(u, 0.48, 0.55)), hydr = range(u, 0.5, 0.58);
      T.state({ z, camX: lerp(-1.5, 1.5, u), lookX: lerp(1.8, -1.8, easeInOut(u)), phoneGlow: 0.25 + 2.5 * phone * (0.6 + 0.4 * Math.sin(t * 8)),
        hydGlow: 0.25 + 2.5 * hydr * (0.6 + 0.4 * Math.sin(t * 8)) }, t);
      big.html = 'har 150 m'; big.a = phone; big.s = 0.75;
      sub.html = 'EMERGENCY PHONE'; sub.a = phone;
      if (hydr > 0) { big.html = 'har 60 m'; big.a = hydr; sub.html = 'FIRE HYDRANT'; sub.a = hydr; }
      view = T; break;
    }
    case 'map': {
      sky(SKY_CLEAR);
      M.state({ snow: 0.3, fog: 0xdcecf7, fogNear: 600, fogFar: 1400, hemi: 0.8, sun: 2.6, clip: 1000, route: easeInOut(range(u, 0.05, 0.45)),
        routeOpacity: 1 - 0.55 * range(u, 0.5, 0.6), tunnel: easeInOut(range(u, 0.48, 0.66)), tunnelColor: 0x22e07a, wall: 0, roadSnow: 0.6 });
      cam.up.set(0, 0, -1);
      cam.position.set(0, lerp(560, 500, u), 40);
      cam.lookAt(0, 0, 0);
      cam.fov = 50; cam.updateProjectionMatrix();
      M.snowfall(t, cam.position, 0);
      lab = [
        { p: M.points.manali, text: 'MANALI', a: range(u, 0.02, 0.1), dy: 40 },
        { p: M.points.leh, text: 'LEH ↑', a: range(u, 0.02, 0.1), dy: -20 },
      ];
      big.html = '−46 km'; big.a = range(u, 0.3, 0.38); big.s = 0.85 + 0.15 * easeOut(range(u, 0.3, 0.42));
      sub.html = '4–5 ghante ki bachat'; sub.a = range(u, 0.62, 0.7);
      view = M; break;
    }
    case 'finale': {
      const out = u > 0.42;
      if (!out) {
        sky('#000');
        const k = u / 0.42;
        T.state({ z: lerp(T.L - 210, T.L - 30, easeInOut(k)), car: lerp(T.L - 195, T.L - 5, k), fogFar: lerp(240, 160, k), fogColor: 0x0c1014 }, t);
        view = T;
      } else {
        sky(SKY_CLEAR);
        const k = (u - 0.42) / 0.58;
        M.state({ snow: 0.55, fog: 0xdcecf7, fogNear: 260, fogFar: 1100, hemi: 1.15, sun: 2.4, clip: 1000, route: 0, tunnel: 0, wall: 0,
          roadSnow: 0, road: false, portal: true, car: lerp(0.0, 0.13, k) });
        cam.up.set(0, 1, 0);
        cam.position.set(lerp(34, 70, easeOut(k)), lerp(TUNNEL_Y + 6, TUNNEL_Y + 40, easeOut(k)), lerp(PORTAL_N - 40, PORTAL_N - 110, easeOut(k)));
        cam.lookAt(0, TUNNEL_Y + lerp(2, 12, k), PORTAL_N + lerp(-6, 10, k));
        cam.fov = 50; cam.updateProjectionMatrix();
        M.snowfall(t, cam.position, 0);
        view = M;
        big.html = 'ATAL TUNNEL'; big.a = range(k, 0.12, 0.25); big.s = 0.8 + 0.2 * easeOut(range(k, 0.12, 0.3));
        sub.html = 'Bharat ki engineering'; sub.a = range(k, 0.35, 0.48);
        $('tricolor').style.opacity = range(k, 0.4, 0.52);
        $('follow').innerHTML = 'Follow karo: aur bhi engineering ke raaz';
        $('follow').style.opacity = range(k, 0.72, 0.82);
      }
      break;
    }
  }
  text('big', big.html, big.a, big.s);
  text('sub', sub.html, sub.a);
  text('badge', badge.html, badge.a);
  view.camera.updateMatrixWorld(); // labels must use this frame's camera, not the last rendered one
  labels(lab, view.camera);
  return view;
}

// ============ entry points ============
window.setup = (timeline) => {
  TL = timeline;
  makeRenderer();
  scenes.mountain = buildMountain();
  scenes.tunnel = buildTunnel();
  scenes.section = buildSection();
  buildChunks();
  window.__spans = sceneSpans();
  return { duration: TL.duration, saddle: SADDLE, tunnelY: TUNNEL_Y, portals: [PORTAL_S, PORTAL_N] };
};

window.renderAt = (t) => {
  const spans = window.__spans;
  const span = spans.find((s) => t >= s.start && t < s.end) || spans[spans.length - 1];
  const view = direct(span, t);
  renderer.render(view.scene, view.camera);
  setCaption(t);
  // white flash on hard scene changes and at the tunnel exit
  let f = 0;
  for (const s of spans.slice(1)) f = Math.max(f, 1 - Math.abs(t - s.start) / 0.1);
  const fin = spans.find((s) => s.name === 'finale');
  if (fin) { const tx = fin.start + 0.42 * (fin.end - fin.start); f = Math.max(f, 1 - Math.abs(t - tx) / 0.25); }
  $('flash').style.opacity = 0.75 * clamp01(f);
  return span.name;
};
window.__ready = true;
