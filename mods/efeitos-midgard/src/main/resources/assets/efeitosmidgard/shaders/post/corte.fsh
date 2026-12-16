#version 150

// Corte's impact frames: a zoom toward the target, the surroundings blurred, then black and white
// with hard contrast, and a frame or two inverted.

uniform sampler2D InSampler;
uniform sampler2D TurvoSampler;

in vec2 texCoord;

uniform vec2 OutSize;
uniform float Mono;
uniform float Inverte;
uniform float Zoom;
uniform float Borrao;
uniform float CentroX;
uniform float CentroY;
// 1 under a shader pack: its scene is far brighter, so the black and white cut starts higher or it all goes white
uniform float Claro;

out vec4 fragColor;

void main() {
    vec2 c = vec2(CentroX, CentroY);
    vec2 uv = c + (texCoord - c) * (1.0 - Zoom);
    vec2 aspecto = vec2(OutSize.x / OutSize.y, 1.0);
    float d = length((uv - c) * aspecto);
    // radial smear outward from the target on top of the blur
    vec2 fora = normalize((uv - c) + 1e-5) * Borrao * 0.012 * smoothstep(0.1, 0.6, d);
    vec3 nitido = texture(InSampler, uv).rgb;
    vec3 turvo = (texture(TurvoSampler, uv).rgb + texture(TurvoSampler, uv + fora).rgb
            + texture(TurvoSampler, uv + 2.0 * fora).rgb) / 3.0;
    vec3 cor = mix(nitido, turvo, Borrao * smoothstep(0.12, 0.55, d));
    float l = dot(cor, vec3(0.299, 0.587, 0.114));
    float bw = smoothstep(mix(0.16, 0.40, Claro), mix(0.62, 0.82, Claro), l);
    cor = mix(cor, vec3(bw), Mono);
    cor = mix(cor, vec3(1.0) - cor, Inverte);
    // a light vignette while it hits
    cor *= 1.0 - Mono * 0.35 * smoothstep(0.45, 0.95, d);
    fragColor = vec4(cor, 1.0);
}
