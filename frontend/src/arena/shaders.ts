import {
  AdditiveBlending,
  BackSide,
  Color,
  DoubleSide,
  type ShaderMaterial,
  type ShaderMaterialParameters,
} from 'three';
import type { Rgb } from './model/tint';

export function setUniform(
  material: ShaderMaterial,
  name: string,
  value: number,
): void {
  const uniform = material.uniforms[name];
  if (uniform) uniform.value = value;
}

export function setColourUniform(
  material: ShaderMaterial,
  [red, green, blue]: Rgb,
): void {
  const value: unknown = material.uniforms.colour?.value;
  if (value instanceof Color) value.setRGB(red, green, blue);
}

function colourUniform([red, green, blue]: Rgb) {
  return { value: new Color(red, green, blue) };
}

/** A soft glow that fades towards the outline of a sphere. */
export function haloShader(): ShaderMaterialParameters {
  return {
    uniforms: { colour: colourUniform([0, 0, 0]) },
    vertexShader: `
      varying vec3 vNormal;
      varying vec3 vView;
      void main() {
        vec4 seen = modelViewMatrix * vec4(position, 1.0);
        vNormal = normalize(normalMatrix * normal);
        vView = normalize(-seen.xyz);
        gl_Position = projectionMatrix * seen;
      }
    `,
    fragmentShader: `
      uniform vec3 colour;
      varying vec3 vNormal;
      varying vec3 vView;
      void main() {
        float depth = abs(dot(normalize(vNormal), normalize(vView)));
        gl_FragColor = vec4(colour, pow(depth, 3.0));
        #include <colorspace_fragment>
      }
    `,
    side: BackSide,
    transparent: true,
    depthWrite: false,
    blending: AdditiveBlending,
  };
}

/** A flat ring that is brightest at its outer edge. */
export function shockwaveShader(): ShaderMaterialParameters {
  return {
    uniforms: { colour: colourUniform([0, 0, 0]), opacity: { value: 0 } },
    vertexShader: `
      varying float vRadius;
      void main() {
        vRadius = length(position.xy);
        gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
      }
    `,
    fragmentShader: `
      uniform vec3 colour;
      uniform float opacity;
      varying float vRadius;
      void main() {
        float band = smoothstep(0.86, 0.98, vRadius);
        gl_FragColor = vec4(colour, opacity * band);
        #include <colorspace_fragment>
      }
    `,
    side: DoubleSide,
    transparent: true,
    depthWrite: false,
    blending: AdditiveBlending,
  };
}

/** Round points of light whose size shrinks with the distance. */
export function particleShader(): ShaderMaterialParameters {
  return {
    uniforms: { pixelScale: { value: 1 } },
    vertexShader: `
      uniform float pixelScale;
      attribute vec3 tint;
      attribute float size;
      varying vec3 vTint;
      void main() {
        vec4 seen = modelViewMatrix * vec4(position, 1.0);
        vTint = tint;
        gl_PointSize = size * pixelScale / -seen.z;
        gl_Position = projectionMatrix * seen;
      }
    `,
    fragmentShader: `
      varying vec3 vTint;
      void main() {
        float glow = 1.0 - smoothstep(0.1, 0.5, length(gl_PointCoord - 0.5));
        gl_FragColor = vec4(vTint, glow);
        #include <colorspace_fragment>
      }
    `,
    transparent: true,
    depthWrite: false,
    blending: AdditiveBlending,
  };
}

/** The blocks of a glyph: toned by depth, glowing and wobbling with heat. */
export function glyphShader(colour: Rgb): ShaderMaterialParameters {
  return {
    uniforms: {
      colour: colourUniform(colour),
      heat: { value: 0 },
      wobble: { value: 0 },
      time: { value: 0 },
      opacity: { value: 1 },
    },
    vertexShader: `
      uniform float heat;
      uniform float wobble;
      uniform float time;
      attribute float tone;
      varying float vShade;
      void main() {
        vec4 local = instanceMatrix * vec4(position, 1.0);
        local.x += wobble * heat * 0.1 * sin(time * 11.0 + local.y * 9.0);
        vec3 facing = normalize(normalMatrix * mat3(instanceMatrix) * normal);
        vShade = tone * (0.45 + 0.55 * max(facing.z, 0.0));
        gl_Position = projectionMatrix * modelViewMatrix * local;
      }
    `,
    fragmentShader: `
      uniform vec3 colour;
      uniform float heat;
      uniform float opacity;
      varying float vShade;
      void main() {
        vec3 hot = vec3(1.0, 0.45, 0.08) * (vShade + 0.8);
        gl_FragColor = vec4(mix(colour * vShade, hot, heat * 0.6), opacity);
        #include <colorspace_fragment>
      }
    `,
    transparent: true,
  };
}
