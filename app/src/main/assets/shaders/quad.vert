#version 300 es
// Working textures keep v = 0 at the top of the picture; only the last pass flips for the display.
in vec2 aPos;
uniform float uFlip;
out vec2 vUv;
void main() {
    vUv = aPos * .5 + .5;
    gl_Position = vec4(aPos.x, aPos.y * uFlip, 0., 1.);
}
