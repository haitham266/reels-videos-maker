#version 300 es
in vec2 aPos;
uniform vec4 uRect;    // centre x,y and half size, 0..1 of the frame, y down
uniform vec4 uTexRect; // left, top, right, bottom
uniform float uFlip;
out vec2 vUv;
out vec2 vLocal;
void main() {
    vec2 s = aPos * .5 + .5;
    vLocal = s;
    vUv = mix(uTexRect.xy, uTexRect.zw, s);
    vec2 p = uRect.xy + aPos * uRect.zw;
    gl_Position = vec4(p.x * 2. - 1., (p.y * 2. - 1.) * uFlip, 0., 1.);
}
