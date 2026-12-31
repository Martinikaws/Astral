import { css, type Palette } from './palette.ts';

const VERTEX = 'attribute vec2 p; void main() { gl_Position = vec4(p, 0.0, 1.0); }';

// Three layers of sines bend the coordinates, then four colours are blended across the result.
const FRAGMENT = `
precision mediump float;
uniform vec2 size;
uniform float time;
uniform vec3 c0, c1, c2, c3;
void main() {
  vec2 q = gl_FragCoord.xy / size;
  q.x *= size.x / size.y;
  vec2 u = q * 1.7;
  u += 0.55 * sin(u.yx * 1.3 + vec2(time * 0.21, -time * 0.17));
  u += 0.35 * sin(u.yx * 2.1 + vec2(-time * 0.13, time * 0.19) + 1.7);
  u += 0.20 * sin(u.yx * 3.3 + time * 0.11 + 4.1);
  float a = 0.5 + 0.5 * sin(u.x * 1.6 + u.y * 0.7);
  float b = 0.5 + 0.5 * sin(u.y * 1.9 - u.x * 0.5 + 2.0);
  vec3 col = mix(mix(c0, c1, smoothstep(0.1, 0.95, a)), mix(c3, c2, a), smoothstep(0.25, 0.9, b));
  // A little noise hides the steps between nearby dark colours.
  float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
  gl_FragColor = vec4(col + (n - 0.5) / 128.0, 1.0);
}`;

/** The picture is soft, so it is drawn this many pixels tall and stretched by the browser. */
const HEIGHT = 120;

/** Flowing colour. Falls back to a still CSS gradient without WebGL. */
export class Backdrop {
  readonly canvas: HTMLCanvasElement;
  #gl: WebGLRenderingContext | null = null;
  #uniforms: Record<string, WebGLUniformLocation | null> = {};
  #palette: Palette | null = null;
  readonly #onRestored: () => void;

  constructor(canvas: HTMLCanvasElement, onRestored: () => void) {
    this.canvas = canvas;
    this.#onRestored = onRestored;
    canvas.addEventListener('webglcontextlost', this.#lost);
    canvas.addEventListener('webglcontextrestored', this.#restored);
    this.#start();
  }

  get animated(): boolean {
    return this.#gl !== null;
  }

  #lost = (event: Event) => {
    event.preventDefault();
    this.#gl = null;
  };

  #restored = () => {
    this.#start();
    this.#onRestored();
  };

  #start(): void {
    const gl = this.canvas.getContext('webgl', {
      alpha: false,
      antialias: false,
      depth: false,
      powerPreference: 'low-power',
      preserveDrawingBuffer: true,
    });
    if (!gl) return;
    const program = gl.createProgram();
    for (const [type, source] of [
      [gl.VERTEX_SHADER, VERTEX],
      [gl.FRAGMENT_SHADER, FRAGMENT],
    ] as const) {
      const shader = gl.createShader(type);
      if (!shader) return;
      gl.shaderSource(shader, source);
      gl.compileShader(shader);
      gl.attachShader(program, shader);
    }
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) return;
    gl.useProgram(program);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    const p = gl.getAttribLocation(program, 'p');
    gl.enableVertexAttribArray(p);
    gl.vertexAttribPointer(p, 2, gl.FLOAT, false, 0, 0);
    for (const name of ['size', 'time', 'c0', 'c1', 'c2', 'c3']) this.#uniforms[name] = gl.getUniformLocation(program, name);
    this.#gl = gl;
    if (this.#palette) this.setPalette(this.#palette);
  }

  setPalette(palette: Palette): void {
    this.#palette = palette;
    const [a, b, c, d] = palette.backdrop;
    this.canvas.style.background = `linear-gradient(120deg, ${css(a)}, ${css(b)}, ${css(c)}, ${css(d)})`;
    palette.backdrop.forEach((rgb, i) => this.#gl?.uniform3f(this.#uniforms[`c${i}`], ...rgb));
  }

  resize(width: number, height: number): void {
    this.canvas.height = HEIGHT;
    this.canvas.width = Math.max(1, Math.round((HEIGHT * width) / Math.max(1, height)));
    this.#gl?.viewport(0, 0, this.canvas.width, this.canvas.height);
  }

  draw(seconds: number): void {
    const gl = this.#gl;
    if (!gl) return;
    gl.uniform2f(this.#uniforms.size, this.canvas.width, this.canvas.height);
    gl.uniform1f(this.#uniforms.time, seconds);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  }

  destroy(): void {
    this.canvas.removeEventListener('webglcontextlost', this.#lost);
    this.canvas.removeEventListener('webglcontextrestored', this.#restored);
    this.#gl?.getExtension('WEBGL_lose_context')?.loseContext();
    this.#gl = null;
  }
}
