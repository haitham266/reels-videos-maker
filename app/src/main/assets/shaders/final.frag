uniform sampler2D uTex, uStar, uBloom;
uniform float uAspect, uTime, uFxG[32];
uniform vec2 uPx;
uniform vec3 uLight, uSplitS, uSplitH;
uniform float uExposure, uContrast, uSaturation, uTemp, uShadows, uHighlights, uSharp, uSplit;
const int GLINT = 1, BLOOM = 15, GOLD_DUST = 17, DIAMOND_DUST = 18, BOKEH = 19, LIGHT_LEAK = 20, LENS_FLARE = 21, FOG = 22, SMOKE = 23, RAIN = 24,
    LIGHT_RAYS = 25, GRAIN = 26, VIGNETTE = 27, LETTERBOX = 28, SOFT_GLOW = 29;

vec3 dust(vec2 q, float dens, float speed, float sz, vec3 tint) {
    vec3 s = vec3(0.);
    for (int i = 0; i < 4; i++) {
        float k = float(i); float sc = dens * (1. + k * .75);
        vec2 p = q * sc + vec2(sin(uTime * .17 + k) * .8 + k * 7.3, uTime * speed * (.5 + .3 * k));
        p.x += .35 * sin(p.y * .9 + k * 2.);
        vec2 id = floor(p), r = hash2(id + k * 31.); vec2 d = fract(p) - .2 - .6 * r;
        float tw = pow(.5 + .5 * sin(uTime * (1. + 3. * r.x) + r.y * 40.), 3.); float a = sz * (.3 + r.y);
        s += tint * (exp(-dot(d, d) / (a * a)) + .16 * exp(-dot(d, d) / (a * a * 6.))) * tw * step(.55, r.x);
    }
    return s;
}

void main() {
    vec2 u = vUv, q = (u - .5) * vec2(uAspect, 1.);
    vec3 c = texture(uTex, u).rgb;
    if (uSharp > 0.) {
        vec3 n = texture(uTex, u + vec2(uPx.x, 0.)).rgb + texture(uTex, u - vec2(uPx.x, 0.)).rgb + texture(uTex, u + vec2(0., uPx.y)).rgb + texture(uTex, u - vec2(0., uPx.y)).rgb;
        c += clamp(luma(c - n * .25) * uSharp * 2.2, -.09, .09);
    }
    c *= exp2(uExposure);
    c *= vec3(1. + .5 * uTemp, 1. + .06 * uTemp, 1. - .55 * uTemp);
    float l = max(luma(c), 1e-4);
    float nl = l + uContrast * (l - .42) * (1. - abs(2. * clamp(l, 0., 1.) - 1.) * .55);
    nl += uShadows * .55 * (1. - smoothstep(0., .5, l)) * (.25 + l) + uHighlights * .5 * smoothstep(.45, 1., l) * l;
    c *= max(nl, 0.) / l; l = luma(c);
    c = mix(vec3(l), c, 1. + uSaturation);
    c = mix(c, c * mix(uSplitS * 1.6 + .55, uSplitH, smoothstep(.05, .75, l)), uSplit);
    float mx = max(c.r, max(c.g, c.b));
    if (mx > .82) c *= (1. - exp(-(mx - .82) * 5.5) * .18) / mx; // roll off as one colour: hue and saturation survive

    c += texture(uStar, u).rgb * uFxG[GLINT] * 1.15;
    vec3 bl = texture(uBloom, u).rgb;
    bl *= 1. - .85 * smoothstep(.30, .72, luma(textureLod(uTex, vec2(.5), 9.).rgb)); // a white set must not wash out
    c += bl * uFxG[BLOOM] * .60;
    c = mix(c, 1. - (1. - c) * (1. - bl * .75), min(1., uFxG[SOFT_GLOW]) * .6);
    if (uFxG[GOLD_DUST] > 0.) c += dust(q, 7., -.12, .055, vec3(1., .74, .36)) * uFxG[GOLD_DUST] * .95;
    if (uFxG[DIAMOND_DUST] > 0.) c += dust(q, 11., .10, .040, vec3(.86, .94, 1.)) * uFxG[DIAMOND_DUST] * .9;
    if (uFxG[BOKEH] > 0.) for (int i = 0; i < 9; i++) {
        float k = float(i); vec2 h = hash2(vec2(k, 2.7)); vec2 p = vec2((h.x - .5) * uAspect * 1.25 + .05 * sin(uTime * .3 + k), fract(h.y - uTime * .018 * (1. + h.x)) * 1.3 - .65);
        float r = .035 + .06 * hash(vec2(k, 9.)), d = length(q - p); float disc = smoothstep(r, r * .86, d) * (.55 + .45 * smoothstep(r * .55, r, d));
        c += uLight * disc * uFxG[BOKEH] * .15 * (.55 + .45 * sin(uTime * .8 + k * 2.)) * smoothstep(.10, .42, length(p));
    }
    if (uFxG[LIGHT_LEAK] > 0.) { float a = fbm(vec2(u.y * 1.6 + uTime * .13, uTime * .09)); c += vec3(1., .50, .20) * uFxG[LIGHT_LEAK] * .55 * a * a * (smoothstep(.55, 1.05, u.x + a * .3) + smoothstep(.40, -.05, u.x - a * .15)); }
    if (uFxG[LENS_FLARE] > 0.) { vec2 f = vec2(.30 * sin(uTime * .35), -.34); vec2 d = q - f; float x = exp(-abs(d.y) * 130.) * exp(-abs(d.x) * 3.2) + .5 * exp(-dot(d, d) * 130.); vec2 g = q + f * .7; x += .10 * smoothstep(.075, .06, length(g)) + .07 * smoothstep(.035, .03, length(q + f * .3)); c += uLight * x * uFxG[LENS_FLARE] * .62; }
    if (uFxG[LIGHT_RAYS] > 0.) { vec2 d = q - vec2(-.42, -.62); float a = atan(d.x, d.y); float r = noise(vec2(a * 9. + uTime * .10, 1.)) * noise(vec2(a * 21. - uTime * .14, 4.)); c += uLight * r * uFxG[LIGHT_RAYS] * .72 * exp(-length(d) * 1.15); }
    if (uFxG[FOG] > 0.) { float f = fbm(q * vec2(1.6, 3.) + vec2(uTime * .07, 0.)); c = mix(c, vec3(.72, .70, .68), uFxG[FOG] * .85 * smoothstep(.35, .85, f) * smoothstep(.45, 1., u.y)); }
    if (uFxG[SMOKE] > 0.) { vec2 w = q * 2.2 + vec2(0., uTime * .11); w += 1.4 * vec2(fbm(w + 1.7), fbm(w + 8.2)); float f = pow(smoothstep(.42, .85, fbm(w)), 1.6); c += vec3(.62, .60, .57) * f * uFxG[SMOKE] * .62; }
    if (uFxG[RAIN] > 0.) for (int i = 0; i < 3; i++) { float k = float(i) + 1.; vec2 p = q * vec2(24. * k, 2.2 * k); p.x += p.y * .10; p.y -= uTime * (5.5 + k); vec2 id = floor(p); float h = hash(id); vec2 f = fract(p); c += vec3(.8, .88, .95) * step(.93, h) * smoothstep(.5, 0., abs(f.x - .5) * 3.) * smoothstep(0., .5, f.y) * smoothstep(1., .6, f.y) * .20 * uFxG[RAIN]; }
    if (uFxG[VIGNETTE] > 0.) { vec2 v = (u - .5) * vec2(1.05, 1.); c *= 1. - uFxG[VIGNETTE] * .85 * smoothstep(.28, .78, length(v)); }
    if (uFxG[GRAIN] > 0.) c += (hash(u * vec2(913., 1571.) + fract(uTime) * 17.) - .5) * .075 * uFxG[GRAIN];
    if (uFxG[LETTERBOX] > 0.) { float b = .085 * uFxG[LETTERBOX]; c *= smoothstep(b, b + .001, u.y) * smoothstep(b, b + .001, 1. - u.y); }
    c += (hash(gl_FragCoord.xy + fract(uTime)) - .5) / 255.; // dither: dark gradients must not band
    o = vec4(clamp(c, 0., 1.), 1.);
}
