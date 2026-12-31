uniform sampler2D uMedia;
uniform float uAspect, uMediaAspect, uTime, uP, uSweep, uSeed;
uniform vec4 uCam;   // zoom, cx, cy, rotation (rad)
uniform vec4 uCam2;  // blur, depthX, depthY, dark
uniform int uFit, uHasMedia, uBgType, uPtN;
uniform vec3 uBg1, uBg2, uLight;
uniform vec2 uFocus;
uniform vec2 uPts[8];
uniform float uFx[32];

const int LIGHT_SWEEP = 0, GLINT = 1, METAL_SHINE = 2, SPOTLIGHT = 3, RIM_LIGHT = 4, FROM_DARK = 5, FOCUS_BLUR = 6, DEPTH = 7,
    TILT_SHIFT = 8, FLOOR_REFLECTION = 9, CAUSTICS = 10, WATER_RIPPLE = 11, SATIN_WAVES = 12, SHADOW_MOTION = 13, DIAMOND_FIRE = 14, SPARKLES = 16;

mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, s, -s, c); }

vec4 blurred(vec2 uv, float r) {
    // Golden-angle disc over a matching mip level: smooth at any radius for a fixed cost.
    // Sampled before the branch: mip selection is undefined inside it and drew a thin line where the blur begins.
    vec4 sharp = texture(uMedia, uv);
    if (r < .0006) return sharp;
    vec2 ts = vec2(textureSize(uMedia, 0));
    float lod = max(0., log2(r * ts.y * .42));
    vec4 s = vec4(0.);
    for (int i = 0; i < 20; i++) {
        float a = float(i) * 2.39996, d = sqrt((float(i) + .5) / 20.) * r;
        s += textureLod(uMedia, uv + vec2(cos(a) * ts.y / ts.x, sin(a)) * d, lod);
    }
    return s / 20.;
}

vec3 background(vec2 uv) {
    vec2 q = (uv - .5) * vec2(uAspect, 1.);
    float t = uTime;
    if (uBgType == 0) {
        if (uHasMedia == 1) {
            float h = max(1., uAspect / uMediaAspect);
            vec3 c = blurred(.5 + q / (vec2(uMediaAspect * h, h) * 1.25), .11).rgb;
            return c * .42;
        }
        return mix(uBg2, uBg1, smoothstep(0., .8, length(q)));
    }
    if (uBgType == 1) return mix(uBg2, uBg1, smoothstep(.0, .85, length(q - vec2(0., -.08))));
    if (uBgType == 2) { // velvet: soft folds with a bright grazing nap
        vec2 w = q * 1.5 + vec2(fbm(q * 1.4 + t * .015), fbm(q * 1.2 + 4.)) * .9;
        float f = sin(w.x * 3.6 + w.y * 2.2 + 2.5 * fbm(w * 1.1)) * .5 + .5;
        float nap = pow(f, 3.) * .85 + .10 + .05 * noise(uv * vec2(uAspect, 1.) * 620.);
        return mix(uBg1, uBg2, nap * smoothstep(1.05, .1, length(q - vec2(-.08, -.12))));
    }
    if (uBgType == 3) { // marble
        vec2 w = q * 1.7 + fbm(q * 2.1 + uSeed) * 1.5;
        float v = abs(fbm(w * 1.7 + 11.) - .5) * 2.;
        float thin = pow(1. - smoothstep(0., .12, v), 1.6);
        float broad = smoothstep(.2, .9, fbm(w * .8 + 3.)) * .22;
        return mix(uBg1, uBg2, clamp(thin * .62 + broad, 0., 1.)) * (1.03 - .22 * length(q));
    }
    if (uBgType == 4) { // silk
        vec2 w = q * rot(.6); w.y += .28 * fbm(w * 1.3 + t * .03);
        float f = sin(w.y * 8.5 + 3.2 * fbm(w * vec2(1., 1.7) + t * .02) + t * .12) * .5 + .5;
        return mix(uBg1, uBg2, pow(f, 1.8)) * (1.08 - .4 * length(q));
    }
    if (uBgType == 5) { // rippled sand
        float n = fbm(q * 2.);
        float r = sin((q.y * 1.4 + q.x * .25 + n * .55) * 46.) * .5 + .5;
        return mix(uBg1, uBg2, .28 + .5 * r + .22 * noise(uv * 700.)) * (1.06 - .5 * length(q - vec2(-.1, -.15)));
    }
    if (uBgType == 6) { // water
        vec2 w = q * 3.4; float s = 0.;
        for (int i = 1; i < 5; i++) { float k = float(i); w += vec2(sin(w.y * 1.3 + t * .5 + k), cos(w.x * 1.2 - t * .4 + k * 2.)) * .55; s += 1. / (.35 + abs(sin(w.x + w.y))); }
        return mix(uBg1, uBg2, clamp(pow(s / 9., 2.4), 0., 1.)) * (1.05 - .5 * length(q));
    }
    // 7: stage, a lit backdrop meeting a floor
    float floorY = .23;
    vec3 wall = mix(uBg2, uBg1, smoothstep(.0, .62, length((q - vec2(0., -.1)) * vec2(1.15, 1.))));
    vec3 fl = mix(uBg2 * .8, uBg1, smoothstep(0., .55, length((q - vec2(0., floorY + .1)) * vec2(.8, 2.6))));
    return mix(wall, fl, smoothstep(floorY - .03, floorY + .05, q.y));
}

float box(vec2 p, vec2 b, float r) { vec2 d = abs(p) - b + r; return length(max(d, 0.)) + min(max(d.x, d.y), 0.) - r; }

void main() {
    vec2 uv = vUv;
    vec2 q = (uv - .5) * vec2(uAspect, 1.);
    if (uHasMedia == 0) { o = vec4(background(uv), 1.); return; }

    float h = max(1., uAspect / uMediaAspect);
    vec2 size = vec2(uMediaAspect * h, h) * uCam.x;
    vec2 centre = uCam.yz;
    vec2 off = vec2(0.);
    if (uFit == 1) {
        float s = min(uAspect * .84 / uMediaAspect, .62);
        float z = 1. + (uCam.x - 1.12) * .42;
        size = vec2(uMediaAspect, 1.) * s * z;
        off = vec2((.5 - uCam.y) * .16 + uCam2.y * .03, -.05 + (.5 - uCam.z) * .10);
        centre = vec2(.5);
    }
    vec2 rq = rot(-uCam.w * (uFit == 1 ? .5 : 1.)) * (q - off);
    vec2 m = centre + rq / size;
    if (uFx[WATER_RIPPLE] > 0.) {
        float a = uFx[WATER_RIPPLE] * .006 * smoothstep(.35, 1., uv.y);
        m += a * vec2(sin(uv.y * 46. + uTime * 2.3) + sin(uv.y * 23. - uTime * 1.4), .6 * sin(uv.x * 28. + uTime * 1.9));
    }
    // 2.5D: the piece sits nearer than its surroundings, approximated by distance from the focus point.
    vec2 fd = (m - uFocus) * vec2(uMediaAspect, 1.);
    float near = exp(-dot(fd, fd) * 7.);
    float dk = .035 * (1. + uFx[DEPTH]);
    if (uFit == 0) m -= uCam2.yz * dk * (near - .35) + (m - uFocus) * near * uCam2.z * .10;
    if (uFx[DEPTH] > 0. && uFit == 0) m += vec2(sin(uTime * .9), cos(uTime * .7)) * .004 * uFx[DEPTH] * (near - .4);

    float b = uCam2.x * .022;
    b += uFx[FOCUS_BLUR] * .010 * smoothstep(.12, .6, length(fd));
    b += uFx[TILT_SHIFT] * .013 * smoothstep(.10, .42, abs(m.y - uFocus.y) * size.y);
    m = clamp(m, uFit == 1 ? vec2(-9.) : vec2(.001), uFit == 1 ? vec2(9.) : vec2(.999));

    vec4 tex = blurred(clamp(m, 0., 1.), b);
    vec3 c = tex.rgb;
    float inside = 1.;
    vec3 bgc = vec3(0.);
    if (uFit == 1 || tex.a < .996) {
        bgc = background(uv);
        vec2 hs = size * .5;
        float d = box(rq, hs, .012);
        inside = 1. - smoothstep(-.0012, .0012, d);
        bool cut = textureLod(uMedia, vec2(.02), 3.).a < .5;
        if (!cut && uFit == 1) {
            bgc *= 1. - .62 * exp(-max(0., box(rq - vec2(.006, .022), hs * .97, .03)) * 26.) * (1. - inside);
            if (uFx[FLOOR_REFLECTION] > 0. && rq.y > hs.y) {
                vec2 r = vec2(m.x, 2. - m.y + .012 / size.y);
                if (r.x > 0. && r.x < 1. && r.y > 0.) bgc = mix(bgc, blurred(r, .006).rgb, uFx[FLOOR_REFLECTION] * .42 * smoothstep(.55, 1., r.y));
            }
        } else if (cut) { // cut-out product: contact shadow and mirrored floor
            float sh = blurred(clamp(m + vec2(-.012, -.030), 0., 1.), .03).a;
            bgc *= 1. - .55 * sh * inside;
            if (uFx[FLOOR_REFLECTION] > 0.) {
                vec2 r = vec2(m.x, 1.86 - m.y);
                if (r.x > 0. && r.x < 1. && r.y > 0. && r.y < 1. && m.y > .9) { vec4 rc = blurred(r, .005); bgc = mix(bgc, rc.rgb / max(rc.a, .01), rc.a * uFx[FLOOR_REFLECTION] * .4 * smoothstep(1.35, .9, m.y)); }
            }
        }
        inside *= tex.a;
        c = tex.a > .01 ? tex.rgb / tex.a : tex.rgb; // uploaded premultiplied
    }

    vec2 gx = dFdx(m), gy = dFdy(m);
    // ---- light on the piece: it multiplies what is there, so the metal and stone keep their own colour ----
    float l = luma(c);
    float avg = luma(textureLod(uMedia, clamp(m, 0., 1.), log2(float(textureSize(uMedia, 0).y) * .035)).rgb);
    float metal = smoothstep(.22, .80, l) * mix(.35, 1., near);
    float diag = dot(uv, vec2(.86, .42));
    if (uFx[LIGHT_SWEEP] > 0.) {
        float pos = fract(uTime / 3.8 + .12) * 2.2 - .45;
        float band = exp(-pow((diag - pos) / .085, 2.)) + .45 * exp(-pow((diag - pos + .16) / .03, 2.));
        c += c * uLight * band * uFx[LIGHT_SWEEP] * (.16 + 1.15 * metal);
    }
    if (uFx[METAL_SHINE] > 0.) {
        float s = sin(l * 7.5 + uv.x * 4. + uv.y * 2.2 - uTime * 1.25);
        c += c * uLight * pow(max(0., s), 6.) * metal * uFx[METAL_SHINE] * .75;
    }
    if (uFx[RIM_LIGHT] > 0.) c += uLight * c * max(0., l - avg) * 2.0 * uFx[RIM_LIGHT];
    if (uFx[CAUSTICS] > 0.) {
        vec2 w = q * 6.; float s = 0.;
        for (int i = 1; i < 4; i++) { float k = float(i); w += vec2(sin(w.y + uTime * .7 + k), cos(w.x - uTime * .55 + k * 1.7)) * .7; s += 1. / (.3 + abs(sin(w.x + w.y))); }
        c += c * uLight * pow(s / 9., 2.6) * uFx[CAUSTICS] * .8;
    }
    if (uFx[SATIN_WAVES] > 0.) c += c * uLight * pow(sin((q.y + q.x * .5 + .2 * fbm(q * 2. + uTime * .06)) * 7. - uTime * .5) * .5 + .5, 4.) * uFx[SATIN_WAVES] * .4;
    if (uFx[SHADOW_MOTION] > 0.) {
        float g = fbm(rot(.5) * q * vec2(2.2, 6.) + vec2(uTime * .10, 0.));
        c *= 1. - uFx[SHADOW_MOTION] * .55 * smoothstep(.42, .62, g);
    }
    if (uFx[DIAMOND_FIRE] > 0. && uFit == 0) {
        float w = smoothstep(.10, .38, l - avg) * smoothstep(.55, .9, l);
        if (w > 0.) {
            vec2 e = vec2(cos(uTime * .8 + m.x * 30.), sin(uTime * .8 + m.y * 30.)) * .0032;
            vec3 f = vec3(textureGrad(uMedia, m + e, gx, gy).r, c.g, textureGrad(uMedia, m - e, gx, gy).b);
            float tw = .5 + .5 * sin(uTime * 3. + 40. * hash(floor(m * 90.)));
            c = mix(c, f * 1.06, w * tw * min(1., uFx[DIAMOND_FIRE]));
        }
    }
    // Bright gold must stay gold: scale the whole colour down instead of letting red clip first.
    c /= max(1., max(c.r, max(c.g, c.b)));
    vec2 fs = uFit == 0 ? (rot(uCam.w) * ((uFocus - centre) * size)) : off;
    if (uFx[SPOTLIGHT] > 0.) {
        float d = length((q - fs) * vec2(1.15, 1.));
        float s = mix(1., .20 + 1.0 * exp(-d * d * 8.5), min(1., uFx[SPOTLIGHT]));
        c *= s; bgc *= mix(1., s, .7);
    }
    float dark = clamp(uCam2.w + uFx[FROM_DARK] * (1. - smoothstep(0., .55, uP)), 0., 1.);
    if (dark > 0.) {
        float lit = 1. - dark;
        if (uSweep >= 0.) lit = max(lit, smoothstep(.12, -.12, diag - uSweep * 2.6 + .05));
        else lit = max(lit, smoothstep(.0, .5, lit * 1.6 - length(q - fs) * dark));
        float k = lit * lit;
        c *= k + (1. - k) * pow(l, 3.) * .55 * smoothstep(1., .6, dark);
        bgc *= k;
    }
    c = mix(bgc, c, inside);

    if (uFx[SPARKLES] > 0. && uPtN > 0) {
        for (int i = 0; i < 8; i++) {
            if (i >= uPtN) break;
            vec2 d = q - (off + rot(uCam.w) * ((uPts[i] - centre) * size));
            float ph = hash(vec2(float(i), uSeed)) * 6.28;
            float tw = pow(max(0., sin(uTime * (1.1 + .5 * hash(vec2(float(i), 3.))) + ph)), 9.);
            float r = (.020 + .020 * hash(vec2(float(i), 5.))) * tw;
            if (r < .001) continue;
            d = rot(.25 * sin(uTime * .4 + ph)) * d;
            float star = exp(-abs(d.x) / (r * .05) - abs(d.y) / (r * .9)) + exp(-abs(d.y) / (r * .05) - abs(d.x) / (r * .9)) + .55 * exp(-dot(d, d) / (r * r * .05));
            c += mix(vec3(1.), uLight, .25) * star * tw * min(1.2, uFx[SPARKLES]) * (1. - dark);
        }
    }
    o = vec4(c, 1.);
}
