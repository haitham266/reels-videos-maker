uniform sampler2D uTex;
uniform float uAspect;
void main() {
    vec3 s = vec3(0.); vec2 px = vec2(1. / uAspect, 1.) * .0026;
    for (int i = -11; i <= 11; i++) {
        float f = float(i), w = exp(-abs(f) * .30);
        s += (texture(uTex, vUv + vec2(px.x * f, 0.)).rgb + texture(uTex, vUv + vec2(0., px.y * f)).rgb) * w;
        s += texture(uTex, vUv + px * f * .45).rgb * w * .3 + texture(uTex, vUv + vec2(px.x, -px.y) * f * .45).rgb * w * .3;
    }
    o = vec4(s * .34, 1.);
}
