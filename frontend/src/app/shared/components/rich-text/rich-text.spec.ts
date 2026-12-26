import { parseRichText, splitSentences } from './rich-text';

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

describe('splitSentences', () => {
  const lines = (text: string) =>
    splitSentences(parseRichText(text)).map((line) => line.map((segment) => segment.text).join('').trim());

  it('splits after a full stop, but not inside a number', () => {
    expect(lines('You spent 2.5 hours there. Wow! Again?')).toEqual([
      'You spent 2.5 hours there.',
      'Wow!',
      'Again?',
    ]);
  });

  it('keeps abbreviations inside event titles together', () => {
    expect(lines('You saw Garden Tour Vol. 2 downtown. You met St. Anne.')).toEqual([
      'You saw Garden Tour Vol. 2 downtown.',
      'You met St. Anne.',
    ]);
  });

  it('keeps the style of a tag that spans two sentences', () => {
    const [first, second] = splitSentences(parseRichText('<b>One. Two</b>'));
    expect(first[0].bold).toBe(true);
    expect(second[0].bold).toBe(true);
  });
});
