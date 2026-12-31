import type { StyleId } from '../types.ts';
import { accordion } from './accordion.ts';
import { comet } from './comet.ts';
import { mosaic } from './mosaic.ts';
import type { Style } from './style.ts';
import { tide } from './tide.ts';

export const STYLES: Record<StyleId, Style> = { tide, comet, mosaic, accordion };
export const STYLE_IDS = Object.keys(STYLES) as StyleId[];
