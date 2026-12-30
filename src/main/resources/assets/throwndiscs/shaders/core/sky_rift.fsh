#version 150
uniform sampler2D Sampler0; // R - высоты после гидроэрозии, G - русла, B - трещины (shape grammar)
uniform sampler2D Sampler1; // шум для 3D
uniform sampler2D Sampler2; // splat-карта: веса четырёх материалов
uniform vec3 CamRel;        // камера относительно центра неба
uniform vec4 Params;        // время (с), радиус, прозрачность, число шагов (качество)
in vec3 ray;
out vec4 fragColor;

const float BOTTOM = -6.0;
const float TOP = 14.0;

float noise(vec3 x) {
    vec3 i = floor(x), f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    vec2 uv = i.xy + vec2(37.0, 17.0) * i.z + f.xy;
    vec2 v = textureLod(Sampler1, (uv + 0.5) / 256.0, 0.0).rg;
    return mix(v.x, v.y, f.z);
}

// Gerstner: гребни острые, впадины широкие; одна волна расходится кольцами от разлома
vec3 wave(vec2 p, vec2 dir, float len, float amp, float t) {
    float k = 6.2831853 / len;
    float phase = k * dot(dir, p) - sqrt(9.8 * k) * t * 0.55;
    return vec3(0.8 * amp * dir.x * cos(phase), amp * sin(phase), 0.8 * amp * dir.y * cos(phase));
}

vec3 gerstner(vec2 p, float t) {
    vec2 radial = p / max(length(p), 0.001);
    float ring = length(p) * 0.33 - t * 2.2;
    float soft = smoothstep(2.0, 14.0, length(p));
    return wave(p, vec2(0.80, 0.60), 43.0, 1.7, t) + wave(p, vec2(-0.45, 0.89), 27.0, 1.0, t)
         + wave(p, vec2(0.10, -0.99), 15.0, 0.55, t)
         + vec3(radial.x * cos(ring), sin(ring), radial.y * cos(ring)) * 0.9 * soft;
}

float density(vec3 q, int octaves) { // q - точка, уже смещённая волнами Герстнера
    float t = Params.x;
    float r = length(q.xz) / Params.y;
    if (r > 1.3 || q.y < BOTTOM || q.y > 15.0) return 0.0;
    vec2 data = textureLod(Sampler0, q.xz / 190.0 + vec2(t * 0.003, 0.0), 0.0).rg;
    float top = -1.0 + data.r * 17.0; // рельеф облачных башен - из эрозии
    // низ тоже неровный (его и видит игрок): свисающие клубы из второй выборки той же карты
    float low = textureLod(Sampler0, q.xz / 75.0 + vec2(0.37, 0.61 - t * 0.004), 0.0).r;
    float bottom = BOTTOM + low * 8.0;
    float profile = smoothstep(bottom, bottom + 1.6, q.y) * (1.0 - smoothstep(top - 3.5, top, q.y));
    if (profile <= 0.0) return 0.0;
    float px = max(1.5, Params.y * 0.028);
    vec2 cell = (floor(q.xz / px) + 0.5) * px;
    float ragged = length(cell) / Params.y + (noise(vec3(cell * 0.21, t * 0.4)) - 0.5) * 0.6;
    float cover = smoothstep(1.2, 0.85, ragged);
    vec3 blocky = (floor(q / px) + 0.5) * px;
    vec3 w = mix(q, blocky, step(0.72, ragged)) * vec3(0.16, 0.22, 0.16) + vec3(t * 0.05, -t * 0.02, t * 0.03);
    float sum = 0.0, amp = 0.55, total = 0.0;
    for (int i = 0; i < octaves; i++) {
        sum += amp * noise(w);
        total += amp;
        w = w * 2.23 + 11.3;
        amp *= 0.55;
    }
    float inner = smoothstep(0.75, 0.2, r); // у разлома облака плотнее
    return clamp((sum / total - 0.50 + data.g * 0.14 + inner * 0.03) * 7.5, 0.0, 1.0) * profile * cover;
}

// Атмосферное рассеяние: Релей + Ми (фаза Хеньи-Гринстейна), источник света - сердце разлома
vec3 atmosphere(vec3 d, vec3 sun) {
    float mu = dot(d, sun);
    vec3 betaR = vec3(0.058, 0.135, 0.331);
    float betaM = 0.21, g = 0.78;
    float air = 1.0 / (max(d.y, 0.0) + 0.18);
    float phaseR = 0.0597 * (1.0 + mu * mu);
    float phaseM = 0.0796 * (1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * mu, 1.5);
    vec3 ext = exp(-(betaR + betaM) * air * 1.5);
    vec3 scatter = (betaR * phaseR + betaM * phaseM) / (betaR + betaM) * (1.0 - ext);
    return scatter * vec3(9.0, 3.2, 1.6) + vec3(0.10, 0.018, 0.016);
}

// Texture splatting: четыре материала смешиваются по весам splat-карты
vec3 splat(vec2 xz, float t) {
    vec2 uv = xz / 190.0 + vec2(t * 0.003, 0.0);
    vec4 w = textureLod(Sampler2, uv, 0.0);
    float a = noise(vec3(xz * 0.9, 1.0)), b = noise(vec3(xz * 0.35, 5.0)), c = noise(vec3(xz * 0.17, 9.0));
    vec3 rock = vec3(0.09, 0.03, 0.035) * (0.5 + a);
    vec3 storm = vec3(0.52, 0.11, 0.07) * (0.6 + 0.8 * b);
    vec3 cloud = vec3(0.98, 0.66, 0.50) * (0.8 + 0.4 * c);
    vec3 plasma = vec3(1.0, 0.96, 0.92);
    return (rock * w.r + storm * w.g + cloud * w.b + plasma * w.a) / (dot(w, vec4(1.0)) + 0.001);
}

// B - "поле расстояний" трещин: 1 на самой трещине, плавный спад вокруг (края не пикселят)
float crack(vec2 xz) {
    vec2 warp = vec2(noise(vec3(xz * 0.45, 2.0)), noise(vec3(xz * 0.45, 7.0))) - 0.5;
    vec2 uv = (xz + warp * 1.6) / (Params.y * 2.3) + 0.5;
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return 0.0;
    return textureLod(Sampler0, uv, 0.0).b;
}

void main() {
    float t = Params.x, radius = Params.y;
    vec3 o = CamRel, d = normalize(ray);
    float dy = abs(d.y) < 0.001 ? 0.001 : d.y;
    float t0 = (BOTTOM - o.y) / dy, t1 = (TOP - o.y) / dy;
    float near = max(min(t0, t1), 0.0), far = max(t0, t1);
    // обрезаем луч цилиндром неба, чтобы не тратить шаги впустую
    float a = max(dot(d.xz, d.xz), 0.0001), b = dot(o.xz, d.xz), rr = radius * 1.3;
    float disc = b * b - a * (dot(o.xz, o.xz) - rr * rr);
    float deep = max(t0, t1);
    if (disc > 0.0) {
        near = max(near, (-b - sqrt(disc)) / a);
        far = min(far, (-b + sqrt(disc)) / a);
    } else {
        far = near;
    }
    if (deep <= 0.0) discard;
    far = min(far, near + radius * 1.4);

    vec3 core = vec3(0.0, 1.0, 0.0);
    vec3 sun = normalize(core - o);

    // задний план: рассеяние + свод разлома с трещинами
    vec2 hit = (o + d * deep).xz;
    float rim = length(hit) / radius + (noise(vec3(hit * 0.07, t * 0.15)) - 0.5) * 0.5;
    float backAlpha = smoothstep(1.3, 0.7, rim) * 0.95;
    vec3 back = mix(atmosphere(d, sun), splat(hit, t) * 0.45, 0.35 * smoothstep(0.2, 0.9, rim));
    float field = crack(hit);
    back += vec3(0.55, 0.42, 0.40) * smoothstep(0.95, 0.1, length(hit) / radius);    // бледная дымка у центра
    vec2 g = hit * 1.3;
    float h = fract(sin(dot(floor(g), vec2(127.1, 311.7))) * 43758.5453);
    back += 1.6 * step(0.975, h) * smoothstep(0.24, 0.05, length(fract(g) - 0.5)) * (0.6 + 0.4 * sin(t * 5.0 + h * 90.0));
    back = mix(back, vec3(0.0), smoothstep(0.82, 0.95, field) * smoothstep(1.0, 0.5, rim));

    // молнии внутри облаков
    float beat = floor(t * 2.6);
    vec3 rnd = fract(sin(vec3(beat * 12.9898, beat * 78.233, beat * 37.719)) * 43758.5453);
    vec3 bolt = vec3(cos(rnd.x * 6.283), 0.0, sin(rnd.x * 6.283)) * radius * (0.25 + 0.7 * rnd.y);
    float flash = step(0.45, rnd.z) * exp(-fract(t * 2.6) * 5.0);

    // объёмные облака
    int steps = int(Params.w);
    float stepLen = max(far - near, 0.0) / float(steps);
    float jitter = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
    vec3 col = vec3(0.0);
    float alpha = 0.0, glow = 0.0;
    for (int i = 0; i < 48; i++) {
        if (i >= steps || alpha > 0.97 || stepLen <= 0.0) break;
        vec3 p = o + d * (near + stepLen * (float(i) + jitter));
        vec3 toCore = core - p;
        float dist = length(toCore);
        glow += (1.0 - alpha) * stepLen * exp(-dist * dist / (radius * radius * 0.03)) * 0.35 / radius;
        vec3 shift = gerstner(p.xz, t);
        float dens = density(p - shift, 5);
        if (dens < 0.01) continue;
        vec3 l = toCore / max(dist, 0.001);
        float shadow = exp(-density(p - shift + l * 1.8, 4) * 3.2 - density(p - shift + l * 6.0, 2) * 1.8);
        float mu = dot(d, l);
        float phase = 0.55 + 0.14 / pow(1.36 - 1.2 * mu, 1.5);
        float r = dist / radius;
        float reach = 1.0 / (1.0 + pow(r / 0.45, 2.0));
        float hot = smoothstep(0.85, 0.15, r); // раскалённая белая масса вокруг разлома
        vec3 albedo = mix(splat(p.xz, t), vec3(1.0, 0.93, 0.87), hot);
        float height = clamp((p.y - BOTTOM) / (TOP - BOTTOM), 0.0, 1.0);
        float carve = 0.35 + 1.9 * smoothstep(0.0, 0.75, height); // свет пробивается во впадины между клубами
        vec3 light = vec3(2.6, 1.9, 1.55) * reach * mix(shadow, 1.0, hot * 0.12) * phase * carve
                   + mix(vec3(0.50, 0.24, 0.20), vec3(0.24, 0.07, 0.08), height) * (1.0 + hot * 0.4);
        vec3 away = p - bolt;
        light += vec3(4.0, 3.0, 2.8) * flash * exp(-dot(away, away) / (radius * radius * 0.02));
        vec3 c = 1.0 - exp(-albedo * light * 1.15);
        float white = smoothstep(0.82, 0.48, r + (noise(p * 0.11) - 0.5) * 0.55);
        float soft = clamp(shadow * 0.9 + height * 1.5 + (1.0 - dens) * 0.5 + (noise(p * 0.3) - 0.5) * 0.7, 0.0, 1.0); // объём на белом
        c = mix(c, mix(vec3(0.80, 0.52, 0.47), vec3(1.25, 1.22, 1.2), soft), white);
        float cover = 1.0 - exp(-dens * stepLen * 1.5);
        col += (1.0 - alpha) * cover * c;
        alpha += (1.0 - alpha) * cover;
    }
    back = 1.0 - exp(-back * 1.3);
    vec3 rgb = col + (1.0 - alpha) * backAlpha * back + vec3(1.0, 0.86, 0.74) * glow;
    float outAlpha = alpha + (1.0 - alpha) * backAlpha;
    float plane = (-2.0 - o.y) / dy;
    if (plane > 0.0) {
        vec2 e = (o + d * plane).xz;
        float px = max(0.8, radius * 0.016);               // "пиксели" осколков
        vec2 cell = (floor(e / px) + 0.5) * px;
        float ang = atan(cell.y, cell.x), rc = length(cell);
        float size = (1.6 + radius * 0.045) * smoothstep(2.6, 4.2, t);
        float spikes = pow(abs(sin(ang * 3.5 + noise(vec3(ang * 2.0, t * 0.8, 1.0)) * 5.0)), 7.0);
        float edge = size * (0.45 + 0.8 * noise(vec3(cell * 0.55, t * 1.9)) + 1.9 * spikes);
        float hole = step(rc, edge) * step(0.01, size);
        float bits = step(0.93, fract(sin(dot(cell, vec2(41.3, 289.1))) * 43758.5453 + floor(t * 3.0) * 0.137))
                   * step(edge, rc) * step(rc, size * 2.6);
        float f = crack(e);
        float reachOut = smoothstep(0.85, 0.25, length(e) / radius) * smoothstep(2.8, 4.5, t);
        float thin = clamp((radius - 48.0) / 52.0, 0.0, 1.0) * 0.06;
        float branch = smoothstep(0.84 + thin, 0.94 + thin * 0.8, f) * reachOut;
        float halo = max(exp(-pow(max(rc - edge, 0.0) / max(size * 0.75, 0.01), 2.0)) * step(0.01, size),
                         smoothstep(0.35, 0.8, f) * reachOut * 0.8) * 0.95;
        rgb = rgb * (1.0 - halo) + vec3(1.0, 0.97, 0.95) * halo;
        outAlpha = outAlpha * (1.0 - halo) + halo;
        float black = max(max(hole, bits), branch);
        rgb = rgb * (1.0 - black) + vec3(0.02, 0.0, 0.01) * black;
        outAlpha = outAlpha * (1.0 - black) + black;
    }
    // миг чёрно-белого перед взмахами, как в видео
    float gray = smoothstep(6.2, 6.6, t) * (1.0 - smoothstep(7.5, 8.1, t));
    rgb = mix(rgb, vec3(dot(rgb, vec3(0.299, 0.587, 0.114))), gray);
    fragColor = vec4(min(rgb, vec3(1.0)), outAlpha) * Params.z;
}
