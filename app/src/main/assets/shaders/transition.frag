uniform sampler2D uA, uB;
uniform float uMix, uAspect, uTime;
uniform int uType;
uniform vec3 uLight;
vec3 A(vec2 u) { return texture(uA, clamp(u, .0, 1.)).rgb; }
vec3 B(vec2 u) { return texture(uB, clamp(u, .0, 1.)).rgb; }
vec2 mir(vec2 u) { return 1. - abs(mod(u, 2.) - 1.); }
vec3 side(vec2 u, bool second) { u = mir(u); return second ? texture(uB, u).rgb : texture(uA, u).rgb; }
float ease(float t) { return t * t * (3. - 2. * t); }
void main() {
    vec2 u = vUv, q = (u - .5) * vec2(uAspect, 1.);
    float t = clamp(uMix, 0., 1.), e = ease(t), k = sin(t * 3.14159);
    bool s = t > .5;
    vec3 c = mix(A(u), B(u), e);
    if (uType == 2) { // blur
        vec3 x = vec3(0.); float r = k * .035;
        for (int i = 0; i < 24; i++) { float a = float(i) * 2.4, d = sqrt((float(i) + .5) / 24.) * r; vec2 v = u + vec2(cos(a) / uAspect, sin(a)) * d; x += mix(A(v), B(v), e); }
        c = x / 24.;
    } else if (uType == 3) { // zoom
        vec3 x = vec3(0.);
        for (int i = 0; i < 12; i++) { float j = float(i) / 12. * .05 * k; x += mix(A(.5 + (u - .5) * (1. - .30 * e - j)), B(.5 + (u - .5) * (1.25 - .25 * e - j)), e); }
        c = x / 12.;
    } else if (uType == 4) { // white flash
        c = (s ? B(u) : A(u)); c = mix(c, vec3(1., .985, .955), pow(k, 1.6) * .96);
    } else if (uType == 5) { // light sweep
        float d = dot(u, vec2(.85, .5)) - (t * 1.9 - .28);
        c = mix(B(u), A(u), smoothstep(-.05, .05, d)); c += uLight * (exp(-d * d * 150.) * .95 + exp(-d * d * 14.) * .22) * smoothstep(0., .12, k);
    } else if (uType == 6 || uType == 7) { // gold dust, diamond spark
        float n = fbm(q * (uType == 6 ? 5. : 9.) + 2.), g = noise(q * (uType == 6 ? 430. : 260.));
        float ed = n * .62 + .19 + (u.x - .5) * .28 - (t * 1.35 - .18);
        c = mix(B(u), A(u), smoothstep(-.015, .015, ed));
        float edge = exp(-ed * ed * 170.) * smoothstep(0., .15, k);
        c += (uType == 6 ? vec3(1., .74, .34) : vec3(.85, .94, 1.)) * edge * (pow(g, 5.) * (uType == 6 ? 5. : 2.6) + .14);
    } else if (uType == 8) { // restrained glitch
        float r = floor(u.y * 26.), j = (hash(vec2(r, floor(t * 14.))) - .5) * .16 * k * step(.55, hash(vec2(r, floor(t * 9.) + 4.)));
        vec2 v = u + vec2(j, 0.); float a = .012 * k;
        c = s ? vec3(B(v + vec2(a, 0)).r, B(v).g, B(v - vec2(a, 0)).b) : vec3(A(v + vec2(a, 0)).r, A(v).g, A(v - vec2(a, 0)).b);
    } else if (uType == 9) { // spin
        vec3 x = vec3(0.);
        for (int i = 0; i < 14; i++) {
            float a = (s ? (e - 1.) : e) * 2.6 + (float(i) / 14. - .5) * .28 * k; float cs = cos(a), sn = sin(a);
            vec2 v = mat2(cs, sn, -sn, cs) * q * (1. - .22 * k); x += side(v / vec2(uAspect, 1.) + .5, s);
        }
        c = x / 14.;
    } else if (uType == 10 || uType == 11 || uType == 25) { // slide, slide up, motion blur
        vec2 dir = uType == 11 ? vec2(0., 1.) : vec2(1., 0.); vec3 x = vec3(0.); float w = uType == 25 ? .30 : .05;
        for (int i = 0; i < 14; i++) {
            float p = e + (float(i) / 14. - .5) * w * k; vec2 v = u + dir * p;
            x += (dot(v, dir) > 1.) ? B(v - dir) : A(v);
        }
        c = x / 14.;
    } else if (uType == 12) { // swipe with a parallax lag
        float x = 1. - e; c = u.x > x ? B(u - vec2(x * .35, 0.)) : A(u + vec2(e * .22, 0.));
        c *= u.x > x ? 1. : 1. - .55 * exp(-(x - u.x) * 14.);
    } else if (uType == 13 || uType == 14) { // circle, diamond
        float d = uType == 13 ? length(q) : (abs(q.x) * 1.35 + abs(q.y)); float r = e * (uType == 13 ? 1.25 : 1.5);
        c = mix(B(.5 + (u - .5) * (1.12 - .12 * e)), A(u), smoothstep(r - .004, r + .004, d));
        c += uLight * exp(-pow((d - r) / .008, 2.)) * .8 * k;
    } else if (uType == 15) { // camera shake
        vec2 j = vec2(sin(t * 61.), cos(t * 47.)) * .028 * k; vec3 x = vec3(0.);
        for (int i = 0; i < 6; i++) x += side(.5 + (u - .5) * .94 + j * (float(i) / 5. - .3), s); c = x / 6.;
    } else if (uType == 16) { // whip pan
        vec3 x = vec3(0.); float p = s ? -pow(1. - t, 3.) * 4. : pow(t, 3.) * 4.;
        for (int i = 0; i < 18; i++) x += side(u + vec2(p + (float(i) / 18. - .5) * .42 * pow(k, 2.), 0.), s); c = x / 18.;
    } else if (uType == 17) { // match cut: both shots share one continuing scale
        c = mix(A(.5 + (u - .5) * (1. - .16 * t)), B(.5 + (u - .5) * (1.16 - .16 * t)), smoothstep(.42, .58, t));
    } else if (uType == 18) { // luma fade
        vec3 b = B(u); c = mix(A(u), b, smoothstep(0., .28, t * 1.28 - (1. - luma(b)) ));
    } else if (uType == 19) { // smooth morph
        vec3 a = A(u), b = B(u); vec2 d = vec2(luma(a) - .5, luma(b) - .5) * .10;
        c = mix(A(u + d * e), B(u - d * (1. - e)), e);
    } else if (uType == 20) { // liquid
        vec2 w = vec2(fbm(q * 3. + t * 1.4), fbm(q * 3. + 9. - t * 1.2)) - .5; c = mix(A(u + w * e * .5), B(u + w * (1. - e) * .5), smoothstep(.3, .7, t + (w.x + w.y) * .35 * k));
    } else if (uType == 21) { // glass ribs
        float r = fract(u.x * 9.) - .5; vec2 v = u + vec2(r * .11 * k, 0.); c = mix(A(v), B(v), smoothstep(.25, .75, t + r * .3 * k)); c += uLight * pow(abs(r) * 2., 10.) * .22 * k;
    } else if (uType == 22) { // luxury reveal: closes to black, opens as a widening vertical light
        vec3 a = A(.5 + (u - .5) * (1. - .05 * t)) * smoothstep(.45, .05, t); float w = smoothstep(.35, 1., t);
        float m = smoothstep(w * .75 + .02, w * .75 - .16, abs(u.x - .5)); c = a + B(.5 + (u - .5) * (1.08 - .08 * t)) * m * smoothstep(.35, .7, t);
        c += uLight * exp(-pow((abs(u.x - .5) - w * .7) / .018, 2.)) * .30 * k * step(.35, t);
    } else if (uType == 23) { // blackout
        c = (s ? B(u) : A(u)) * smoothstep(.05, .5, abs(t - .5));
    } else if (uType == 24) { // seamless zoom through
        vec3 x = vec3(0.); float z = s ? mix(2.6, 1., 1. - pow(1. - t, 3.) * 8. * .999) : 1. / (1. + 14. * pow(t, 3.));
        if (s) z = 1. + 1.4 * pow((1. - t) * 2., 3.);
        for (int i = 0; i < 16; i++) x += side(.5 + (u - .5) * z * (1. + (float(i) / 16. - .5) * .22 * k), s); c = x / 16.;
    } else if (uType == 26) { // crystal facets
        vec2 g = q * 5.; vec2 id = floor(g), f = fract(g); float m = 9.; vec2 mi = vec2(0.);
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) { vec2 n = vec2(float(x), float(y)); vec2 r = n + hash2(id + n) - f; float d = dot(r, r); if (d < m) { m = d; mi = id + n; } }
        vec2 v = (hash2(mi) - .5) * .20 * k; float th = hash(mi + 3.); float w = smoothstep(th * .7, th * .7 + .3, t);
        c = mix(A(u + v), B(u + v), w); c += uLight * pow(hash(mi + 8.), 6.) * .55 * k;
    }
    o = vec4(c, 1.);
}
