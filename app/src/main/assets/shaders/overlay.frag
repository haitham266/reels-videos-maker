uniform sampler2D uTex;
uniform float uAlpha, uBlur, uShine, uReveal, uDissolve, uDark;
uniform int uRtl;
uniform vec3 uLight;
in vec2 vLocal;
void main() {
    vec4 c = vec4(0.);
    if (uBlur > .001) {
        vec2 px = 1. / vec2(textureSize(uTex, 0));
        for (int i = 0; i < 20; i++) { float a = float(i) * 2.4, r = sqrt((float(i) + .5) / 20.) * uBlur * 34.; c += textureLod(uTex, vUv + vec2(cos(a), sin(a)) * px * r, min(4., uBlur * 5.)); }
        c /= 20.;
    } else c = texture(uTex, vUv);
    float x = uRtl == 1 ? 1. - vLocal.x : vLocal.x;
    if (uReveal < 1.) { float e = uReveal * 1.16; c *= smoothstep(e, e - .16, x); }
    if (uDissolve < 1.) {
        float n = .55 * noise(vUv * 46.) + .45 * noise(vUv * 13. + 3.); float w = smoothstep(n - .04, n + .04, uDissolve * 1.12 - .04);
        float ed = exp(-pow((n - uDissolve) / .07, 2.)) * step(.01, uDissolve); c = c * w + vec4(uLight * ed * c.a, 0.) * .9;
    }
    c.rgb *= 1. - uDark;
    if (uShine > -1.) { float d = (vLocal.x + vLocal.y * .35) - uShine; c.rgb += c.a * mix(vec3(1.), uLight, .3) * (exp(-d * d * 260.) * .85 + exp(-d * d * 40.) * .22); }
    o = c * uAlpha;
}
