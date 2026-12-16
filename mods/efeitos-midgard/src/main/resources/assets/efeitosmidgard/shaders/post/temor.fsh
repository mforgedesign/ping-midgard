#version 150

// Temor: blurred, greyed and darkened view, except a clear spot on the presence sized to how big it looks.

uniform sampler2D InSampler;
uniform sampler2D TurvoSampler;

uniform vec2 OutSize;
uniform float Forca;
uniform float Pulso;
uniform float CentroX;
uniform float CentroY;
uniform float Buraco;
uniform float Visivel;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 nitido = texture(InSampler, texCoord).rgb;
    vec3 turvo = texture(TurvoSampler, texCoord).rgb;

    // distance from the presence in screen heights, so the spot stays round
    vec2 p = (texCoord - vec2(CentroX, CentroY)) * vec2(OutSize.x / OutSize.y, 1.0);
    float d = length(p);
    float foco = Visivel * (1.0 - smoothstep(Buraco, Buraco * 2.0 + 0.04, d));

    float m = clamp(Forca * (1.0 - foco), 0.0, 1.0);
    vec3 c = mix(nitido, turvo, m);

    // colour drains toward grey the farther from the presence, so only where it stands keeps its full colour
    // and the eye goes to it; with the presence off screen the whole view is evenly drained
    float longe = mix(1.0, smoothstep(Buraco * 0.9, Buraco * 2.0 + 0.55, d), Visivel);
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(c, vec3(l) * vec3(0.95, 0.89, 0.93), clamp(0.75 * Forca * longe, 0.0, 1.0));

    // dark edges that close in a little on each heartbeat; the spot stays lit
    vec2 v = (texCoord - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float vinheta = smoothstep(0.30 - 0.06 * Pulso, 0.95, length(v));
    c *= 1.0 - (0.5 * Forca + 0.15 * Pulso) * vinheta * (1.0 - foco);

    fragColor = vec4(c, 1.0);
}
