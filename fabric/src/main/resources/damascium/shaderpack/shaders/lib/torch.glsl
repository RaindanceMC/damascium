// The light of a torch
const vec3 TORCH = mix(vec3(1.0, 0.86, 0.74), vec3(1.0, 0.50, 0.19), 0.72 * float(TORCH_WARMTH) / 100.0) * 2.1 * float(TORCH_BRIGHTNESS) / 100.0;
