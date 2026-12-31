#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision mediump float;
uniform samplerExternalOES uTex;
uniform mat4 uTexMatrix;
in vec2 vUv;
out vec4 o;
void main() { o = vec4(texture(uTex, (uTexMatrix * vec4(vUv.x, 1. - vUv.y, 0., 1.)).xy).rgb, 1.); }
