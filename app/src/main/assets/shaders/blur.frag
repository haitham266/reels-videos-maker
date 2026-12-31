uniform sampler2D uTex;
uniform vec2 uDir;
uniform float uThreshold;
void main() {
    vec3 s = vec3(0.); float n = 0.;
    for (int i = -8; i <= 8; i++) {
        float w = exp(-float(i * i) / 26.); vec3 c = textureLod(uTex, vUv + uDir * float(i), uThreshold > 0. ? 3. : 0.).rgb;
        if (uThreshold > 0.) c *= smoothstep(uThreshold, uThreshold + .3, luma(c));
        s += c * w; n += w;
    }
    o = vec4(s / n, 1.);
}
