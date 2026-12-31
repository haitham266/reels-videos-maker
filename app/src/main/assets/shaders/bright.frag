// Picks real specular points: brighter than their own neighbourhood, so white backdrops never sparkle.
uniform sampler2D uTex;
uniform float uTime, uAspect;
void main() {
    vec3 c = textureLod(uTex, vUv, 1.).rgb; float l = luma(c), a = luma(textureLod(uTex, vUv, 5.).rgb);
    float w = smoothstep(.16, .42, l - a) * smoothstep(.70, .97, l);
    vec2 id = floor(vUv * vec2(uAspect, 1.) * 26.);
    float tw = pow(.5 + .5 * sin(uTime * (1.2 + 1.6 * hash(id)) + 6.28 * hash(id + 4.)), 3.);
    o = vec4(c * w * (.08 + .92 * tw), 1.);
}
