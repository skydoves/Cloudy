/** The frame that Band.kt gives the letters too: Martian Mono is 0.6 em wide, set to 96.5% of the band. */
export function frame(letters: number): string {
  const width = letters * 60;
  return [-(width / 0.965 - width) / 2, -91.6, width / 0.965, 121.3].join(' ');
}
