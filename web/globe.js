import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { geoEquirectangular, geoGraticule10, geoPath } from 'd3-geo';
import { feature } from 'topojson-client';
import landTopology from 'world-atlas/land-110m.json';
import { cities, routes } from './data.js';

const EARTH_RADIUS = 2.15;
const DEG_TO_RAD = Math.PI / 180;
const Z_AXIS = new THREE.Vector3(0, 0, 1);

export function latLonToVector3(lat, lon, radius = EARTH_RADIUS) {
  const latitude = lat * DEG_TO_RAD;
  const longitude = lon * DEG_TO_RAD;
  const cosLatitude = Math.cos(latitude);

  return new THREE.Vector3(
    radius * cosLatitude * Math.cos(longitude),
    radius * Math.sin(latitude),
    -radius * cosLatitude * Math.sin(longitude),
  );
}

function createEarthTexture(renderer) {
  const canvas = document.createElement('canvas');
  canvas.width = 2048;
  canvas.height = 1024;
  const context = canvas.getContext('2d');
  const { width, height } = canvas;

  const ocean = context.createLinearGradient(0, 0, 0, height);
  ocean.addColorStop(0, '#0a2531');
  ocean.addColorStop(0.45, '#0a3a44');
  ocean.addColorStop(1, '#081e29');
  context.fillStyle = ocean;
  context.fillRect(0, 0, width, height);

  const projection = geoEquirectangular()
    .scale(width / (2 * Math.PI))
    .translate([width / 2, height / 2])
    .precision(0.15);
  const path = geoPath(projection, context);
  const land = feature(landTopology, landTopology.objects.land);

  context.beginPath();
  path(geoGraticule10());
  context.strokeStyle = 'rgba(75, 160, 148, 0.12)';
  context.lineWidth = 0.65;
  context.stroke();

  const landFill = context.createLinearGradient(0, 0, 0, height);
  landFill.addColorStop(0, '#2c5b50');
  landFill.addColorStop(0.48, '#1d8068');
  landFill.addColorStop(1, '#174d43');
  context.beginPath();
  path(land);
  context.fillStyle = landFill;
  context.shadowColor = 'rgba(78, 216, 180, 0.24)';
  context.shadowBlur = 5;
  context.fill();
  context.shadowBlur = 0;

  context.save();
  context.beginPath();
  path(land);
  context.clip();
  const dotCanvas = document.createElement('canvas');
  dotCanvas.width = 8;
  dotCanvas.height = 8;
  const dotContext = dotCanvas.getContext('2d');
  dotContext.fillStyle = 'rgba(139, 240, 207, 0.19)';
  dotContext.beginPath();
  dotContext.arc(2, 2, 0.8, 0, Math.PI * 2);
  dotContext.fill();
  context.fillStyle = context.createPattern(dotCanvas, 'repeat');
  context.fillRect(0, 0, width, height);
  context.restore();

  context.beginPath();
  path(land);
  context.strokeStyle = 'rgba(104, 210, 179, 0.72)';
  context.lineWidth = 0.85;
  context.stroke();

  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  texture.anisotropy = Math.min(8, renderer.capabilities.getMaxAnisotropy());
  return texture;
}

function createGlowTexture() {
  const canvas = document.createElement('canvas');
  canvas.width = 128;
  canvas.height = 128;
  const context = canvas.getContext('2d');
  const gradient = context.createRadialGradient(64, 64, 0, 64, 64, 64);
  gradient.addColorStop(0, 'rgba(255,255,255,1)');
  gradient.addColorStop(0.12, 'rgba(255,255,255,0.9)');
  gradient.addColorStop(0.35, 'rgba(255,255,255,0.26)');
  gradient.addColorStop(1, 'rgba(255,255,255,0)');
  context.fillStyle = gradient;
  context.fillRect(0, 0, 128, 128);
  return new THREE.CanvasTexture(canvas);
}

function createStarfield() {
  let seed = 7139;
  const random = () => {
    seed = (seed * 16807) % 2147483647;
    return (seed - 1) / 2147483646;
  };
  const count = 1450;
  const positions = new Float32Array(count * 3);
  const colors = new Float32Array(count * 3);
  const color = new THREE.Color();

  for (let index = 0; index < count; index += 1) {
    const radius = 22 + random() * 24;
    const theta = random() * Math.PI * 2;
    const phi = Math.acos(2 * random() - 1);
    positions[index * 3] = radius * Math.sin(phi) * Math.cos(theta);
    positions[index * 3 + 1] = radius * Math.cos(phi);
    positions[index * 3 + 2] = radius * Math.sin(phi) * Math.sin(theta);

    const brightness = 0.35 + random() * 0.55;
    color.setRGB(brightness * 0.67, brightness * 0.88, brightness);
    colors[index * 3] = color.r;
    colors[index * 3 + 1] = color.g;
    colors[index * 3 + 2] = color.b;
  }

  const geometry = new THREE.BufferGeometry();
  geometry.setAttribute('position', new THREE.BufferAttribute(positions, 3));
  geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3));
  const material = new THREE.PointsMaterial({
    size: 0.035,
    transparent: true,
    opacity: 0.72,
    vertexColors: true,
    depthWrite: false,
    sizeAttenuation: true,
  });
  return new THREE.Points(geometry, material);
}

function createAtmosphere() {
  return new THREE.Mesh(
    new THREE.SphereGeometry(EARTH_RADIUS * 1.075, 96, 96),
    new THREE.ShaderMaterial({
      vertexShader: `
        varying vec3 vNormal;
        varying vec3 vViewPosition;
        void main() {
          vec4 mvPosition = modelViewMatrix * vec4(position, 1.0);
          vNormal = normalize(normalMatrix * normal);
          vViewPosition = -mvPosition.xyz;
          gl_Position = projectionMatrix * mvPosition;
        }
      `,
      fragmentShader: `
        varying vec3 vNormal;
        varying vec3 vViewPosition;
        void main() {
          float rim = 1.0 - abs(dot(normalize(vNormal), normalize(vViewPosition)));
          float glow = pow(rim, 3.1);
          gl_FragColor = vec4(vec3(0.18, 0.95, 0.77) * glow * 1.25, glow * 0.58);
        }
      `,
      transparent: true,
      blending: THREE.AdditiveBlending,
      side: THREE.FrontSide,
      depthWrite: false,
    }),
  );
}

function getHomeDistance(aspect) {
  return 9.6 * Math.max(1, 0.72 / aspect);
}

export function createGlobe(container, callbacks = {}) {
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(38, 1, 0.1, 100);
  const renderer = new THREE.WebGLRenderer({
    antialias: true,
    alpha: true,
    powerPreference: 'high-performance',
  });
  renderer.setClearColor(0x000000, 0);
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 1.75));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.08;
  renderer.domElement.setAttribute('aria-hidden', 'true');
  container.appendChild(renderer.domElement);

  const controls = new OrbitControls(camera, renderer.domElement);
  controls.enableDamping = true;
  controls.dampingFactor = 0.065;
  controls.enablePan = false;
  controls.rotateSpeed = 0.5;
  controls.zoomSpeed = 0.75;
  controls.autoRotateSpeed = 0.42;
  controls.minPolarAngle = 0.08;
  controls.maxPolarAngle = Math.PI - 0.08;

  scene.add(createStarfield());
  scene.add(new THREE.AmbientLight(0x8dc9bb, 1.05));
  const sunlight = new THREE.DirectionalLight(0xc6fff1, 2.2);
  sunlight.position.set(-4, 2.2, -4);
  scene.add(sunlight);
  const rimLight = new THREE.DirectionalLight(0x1d9f94, 0.48);
  rimLight.position.set(4, -1, -3);
  scene.add(rimLight);

  const earthGroup = new THREE.Group();
  scene.add(earthGroup);
  const earthTexture = createEarthTexture(renderer);
  const earth = new THREE.Mesh(
    new THREE.SphereGeometry(EARTH_RADIUS, 128, 96),
    new THREE.MeshPhongMaterial({
      map: earthTexture,
      emissiveMap: earthTexture,
      emissive: 0x0a5143,
      emissiveIntensity: 0.42,
      specular: 0x174f48,
      shininess: 9,
    }),
  );
  earthGroup.add(earth);
  earthGroup.add(createAtmosphere());

  const glowTexture = createGlowTexture();
  const cityMap = new Map(cities.map((city) => [city.id, city]));
  const markerGeometry = new THREE.SphereGeometry(0.026, 12, 12);
  const hitGeometry = new THREE.SphereGeometry(0.09, 8, 8);
  const ringGeometry = new THREE.RingGeometry(0.043, 0.054, 32);
  const markerMaterial = new THREE.MeshBasicMaterial({ color: 0x8fffe5 });
  const selectedMarkerMaterial = new THREE.MeshBasicMaterial({ color: 0xffffff });
  const ringMaterial = new THREE.MeshBasicMaterial({
    color: 0x5debd0,
    transparent: true,
    opacity: 0.58,
    side: THREE.DoubleSide,
    depthWrite: false,
  });
  const selectedRingMaterial = new THREE.MeshBasicMaterial({
    color: 0xb3ffec,
    transparent: true,
    opacity: 0.92,
    side: THREE.DoubleSide,
    depthWrite: false,
  });
  const hitMaterial = new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false });
  const glowMaterial = new THREE.SpriteMaterial({
    map: glowTexture,
    color: 0x5debd0,
    transparent: true,
    opacity: 0.72,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  });

  const markers = [];
  const hitTargets = [];
  let selectedMarker = null;

  cities.forEach((city) => {
    const normal = latLonToVector3(city.lat, city.lon, 1).normalize();
    const marker = new THREE.Group();
    marker.position.copy(normal).multiplyScalar(EARTH_RADIUS + 0.025);
    marker.quaternion.setFromUnitVectors(Z_AXIS, normal);
    marker.userData.city = city;
    marker.userData.normal = normal;

    const core = new THREE.Mesh(markerGeometry, markerMaterial);
    core.position.z = 0.012;
    marker.add(core);

    const ring = new THREE.Mesh(ringGeometry, ringMaterial);
    ring.position.z = 0.004;
    marker.add(ring);

    const glow = new THREE.Sprite(glowMaterial);
    glow.scale.setScalar(0.16);
    glow.position.z = 0.02;
    marker.add(glow);

    const hitTarget = new THREE.Mesh(hitGeometry, hitMaterial);
    hitTarget.userData.city = city;
    hitTarget.userData.marker = marker;
    marker.add(hitTarget);
    hitTargets.push(hitTarget);

    marker.userData.core = core;
    marker.userData.ring = ring;
    marker.userData.glow = glow;
    earthGroup.add(marker);
    markers.push(marker);
  });

  const routeMaterial = new THREE.LineBasicMaterial({
    color: 0x55d9c2,
    transparent: true,
    opacity: 0.32,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  });
  const routeGlowMaterial = new THREE.SpriteMaterial({
    map: glowTexture,
    color: 0x8ffff0,
    transparent: true,
    opacity: 0.9,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  });
  const animatedRoutes = [];

  routes.forEach((route, index) => {
    const from = cityMap.get(route.from);
    const to = cityMap.get(route.to);
    const start = latLonToVector3(from.lat, from.lon, EARTH_RADIUS + 0.035);
    const end = latLonToVector3(to.lat, to.lon, EARTH_RADIUS + 0.035);
    const angle = start.angleTo(end);
    const midpoint = start.clone().add(end).normalize()
      .multiplyScalar(EARTH_RADIUS + 0.2 + angle * 0.48);
    const curve = new THREE.QuadraticBezierCurve3(start, midpoint, end);
    const line = new THREE.Line(
      new THREE.BufferGeometry().setFromPoints(curve.getPoints(72)),
      routeMaterial,
    );
    earthGroup.add(line);

    const pulse = new THREE.Sprite(routeGlowMaterial);
    pulse.scale.setScalar(0.12);
    earthGroup.add(pulse);
    animatedRoutes.push({
      curve,
      pulse,
      position: new THREE.Vector3(),
      offset: (index * 0.173) % 1,
      speed: 0.055 + (index % 4) * 0.007,
    });
  });

  const raycaster = new THREE.Raycaster();
  const pointer = new THREE.Vector2();
  let pointerDown = null;
  let homeDistance = 9.6;
  let focusAnimation = null;
  let animationFrame = 0;
  let previousTime = performance.now();
  const cameraDirection = new THREE.Vector3();
  const identityQuaternion = new THREE.Quaternion();
  const animationQuaternion = new THREE.Quaternion();

  function pickCity(event) {
    const bounds = renderer.domElement.getBoundingClientRect();
    pointer.x = ((event.clientX - bounds.left) / bounds.width) * 2 - 1;
    pointer.y = -((event.clientY - bounds.top) / bounds.height) * 2 + 1;
    raycaster.setFromCamera(pointer, camera);
    const intersections = raycaster.intersectObjects(hitTargets, false);
    const hit = intersections.find(({ object }) => object.userData.marker.visible);
    return hit ? hit.object.userData.city : null;
  }

  function onPointerDown(event) {
    if (event.button !== 0) return;
    pointerDown = { x: event.clientX, y: event.clientY };
    callbacks.onHover?.(null);
  }

  function onPointerUp(event) {
    if (!pointerDown || event.button !== 0) return;
    const distance = Math.hypot(event.clientX - pointerDown.x, event.clientY - pointerDown.y);
    pointerDown = null;
    if (distance > 5) return;
    const city = pickCity(event);
    if (city) callbacks.onCitySelect?.(city);
  }

  function onPointerMove(event) {
    if (event.pointerType === 'touch' || pointerDown) {
      callbacks.onHover?.(null);
      return;
    }
    const city = pickCity(event);
    renderer.domElement.style.cursor = city ? 'pointer' : '';
    callbacks.onHover?.(city ? { city, x: event.clientX, y: event.clientY } : null);
  }

  function onPointerLeave() {
    pointerDown = null;
    renderer.domElement.style.cursor = '';
    callbacks.onHover?.(null);
  }

  function onControlsStart() {
    focusAnimation = null;
    callbacks.onInteract?.();
  }

  function onControlsEnd() {
    callbacks.onInteractEnd?.();
  }

  renderer.domElement.addEventListener('pointerdown', onPointerDown);
  renderer.domElement.addEventListener('pointerup', onPointerUp);
  renderer.domElement.addEventListener('pointermove', onPointerMove);
  renderer.domElement.addEventListener('pointerleave', onPointerLeave);
  controls.addEventListener('start', onControlsStart);
  controls.addEventListener('end', onControlsEnd);

  function animateCamera(direction, distance) {
    const startDirection = camera.position.clone().normalize();
    focusAnimation = {
      startTime: performance.now(),
      duration: reducedMotion ? 1 : 850,
      startDirection,
      endDirection: direction.clone().normalize(),
      startDistance: camera.position.length(),
      endDistance: distance,
      rotation: new THREE.Quaternion().setFromUnitVectors(startDirection, direction.clone().normalize()),
    };
  }

  function resize() {
    const { width, height } = container.getBoundingClientRect();
    if (!width || !height) return;
    const previousHomeDistance = homeDistance;
    const zoomRatio = camera.position.length() / previousHomeDistance;
    const aspect = width / height;
    homeDistance = getHomeDistance(aspect);

    camera.aspect = aspect;
    const horizontalOffset = width > 900 ? -width * 0.065 : width > 800 ? -width * 0.025 : 0;
    camera.setViewOffset(width, height, horizontalOffset, 0, width, height);
    camera.updateProjectionMatrix();
    renderer.setSize(width, height, false);
    controls.minDistance = homeDistance * 0.66;
    controls.maxDistance = homeDistance * 1.65;

    if (!focusAnimation && camera.position.length() > 0) {
      camera.position.setLength(homeDistance * THREE.MathUtils.clamp(zoomRatio, 0.66, 1.65));
    } else if (camera.position.length() === 0) {
      camera.position.copy(latLonToVector3(18, 105, homeDistance));
    }
    controls.update();
  }

  const resizeObserver = new ResizeObserver(resize);
  resizeObserver.observe(container);
  resize();

  function animate(time) {
    animationFrame = requestAnimationFrame(animate);
    if (document.hidden) {
      previousTime = time;
      return;
    }
    const delta = Math.min((time - previousTime) / 1000, 0.05);
    previousTime = time;

    if (focusAnimation) {
      const progress = Math.min((time - focusAnimation.startTime) / focusAnimation.duration, 1);
      const eased = 1 - Math.pow(1 - progress, 3);
      animationQuaternion.slerpQuaternions(identityQuaternion, focusAnimation.rotation, eased);
      camera.position.copy(focusAnimation.startDirection)
        .applyQuaternion(animationQuaternion)
        .multiplyScalar(THREE.MathUtils.lerp(focusAnimation.startDistance, focusAnimation.endDistance, eased));
      if (progress === 1) focusAnimation = null;
    }

    controls.update(delta);
    cameraDirection.copy(camera.position).normalize();
    markers.forEach((marker) => {
      marker.visible = marker.userData.normal.dot(cameraDirection) > 0.035;
    });

    animatedRoutes.forEach((route) => {
      const progress = reducedMotion ? 0.55 : (time * 0.001 * route.speed + route.offset) % 1;
      route.pulse.position.copy(route.curve.getPoint(progress, route.position));
    });

    if (selectedMarker && !reducedMotion) {
      const pulse = 1 + Math.sin(time * 0.004) * 0.14;
      selectedMarker.userData.ring.scale.setScalar(pulse);
      selectedMarker.userData.glow.scale.setScalar(0.23 + Math.sin(time * 0.004) * 0.02);
    }

    renderer.render(scene, camera);
  }
  animationFrame = requestAnimationFrame(animate);

  return {
    setAutoRotate(enabled) {
      controls.autoRotate = enabled && !reducedMotion;
    },
    focusCity(city) {
      const direction = latLonToVector3(city.lat, city.lon, 1).normalize();
      animateCamera(direction, homeDistance * (container.clientWidth > 900 ? 0.94 : 1));
    },
    resetView() {
      animateCamera(latLonToVector3(18, 105, 1).normalize(), homeDistance);
    },
    setSelectedCity(cityId) {
      if (selectedMarker) {
        selectedMarker.userData.core.material = markerMaterial;
        selectedMarker.userData.ring.material = ringMaterial;
        selectedMarker.userData.ring.scale.setScalar(1);
        selectedMarker.userData.glow.scale.setScalar(0.16);
      }
      selectedMarker = markers.find((marker) => marker.userData.city.id === cityId) || null;
      if (selectedMarker) {
        selectedMarker.userData.core.material = selectedMarkerMaterial;
        selectedMarker.userData.ring.material = selectedRingMaterial;
        selectedMarker.userData.glow.scale.setScalar(0.23);
      }
    },
    dispose() {
      cancelAnimationFrame(animationFrame);
      resizeObserver.disconnect();
      controls.removeEventListener('start', onControlsStart);
      controls.removeEventListener('end', onControlsEnd);
      controls.dispose();
      renderer.domElement.removeEventListener('pointerdown', onPointerDown);
      renderer.domElement.removeEventListener('pointerup', onPointerUp);
      renderer.domElement.removeEventListener('pointermove', onPointerMove);
      renderer.domElement.removeEventListener('pointerleave', onPointerLeave);
      scene.traverse((object) => {
        object.geometry?.dispose();
        if (object.material) {
          const materials = Array.isArray(object.material) ? object.material : [object.material];
          materials.forEach((material) => material.dispose());
        }
      });
      earthTexture.dispose();
      glowTexture.dispose();
      renderer.dispose();
      renderer.domElement.remove();
    },
  };
}
