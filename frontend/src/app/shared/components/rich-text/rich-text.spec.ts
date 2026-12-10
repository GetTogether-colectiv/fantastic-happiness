import { parseRichText } from './rich-text';

describe('parseRichText', () => {
  it('returns plain text as one segment', () => {
    expect(parseRichText('Hello there')).toEqual([
      { text: 'Hello there', bold: false, italic: false, color: null },
    ]);
  });

  it('styles bold, italic and colored text, also nested', () => {
    const segments = parseRichText('a <b>b</b> <span color="gold">c <i>d</i></span>');

    expect(segments.map((segment) => segment.text)).toEqual(['a ', 'b', ' ', 'c ', 'd']);
    expect(segments[1]).toMatchObject({ bold: true, color: null });
    expect(segments[3]).toMatchObject({ color: 'gold', italic: false });
    expect(segments[4]).toMatchObject({ color: 'gold', italic: true });
  });

  it('keeps unsupported or unsafe tags as literal text', () => {
    const text = '<script>x</script><a href="y">l</a><span color="red">r</span><b onclick="x">o</b>';

    const segments = parseRichText(text);

    expect(segments.map((segment) => segment.text).join('')).toBe(text);
    expect(segments.every((segment) => !segment.bold && segment.color === null)).toBe(true);
  });

  it('ignores a closing tag that does not match', () => {
    expect(parseRichText('x</b>y').map((segment) => segment.text).join('')).toBe('x</b>y');
  });
});
