export const RICH_TEXT_COLORS = ['gold', 'coral', 'mint', 'sky', 'pink'] as const;
export type RichTextColor = (typeof RICH_TEXT_COLORS)[number];

export interface RichTextSegment {
  text: string;
  bold: boolean;
  italic: boolean;
  color: RichTextColor | null;
}

const TAG = /<(\/?)(b|i|span)(?: color="([a-z]+)")?>/g;

function isColor(value: string): value is RichTextColor {
  return (RICH_TEXT_COLORS as readonly string[]).includes(value);
}

/**
 * Splits text with the few supported tags (<b>, <i>, <span color="gold">) into styled segments.
 * Anything else, including other tags, stays literal text: nothing is ever treated as HTML.
 */
export function parseRichText(text: string): RichTextSegment[] {
  const segments: RichTextSegment[] = [];
  const open: { name: string; color: RichTextColor | null }[] = [];
  let position = 0;

  const push = (end: number) => {
    const chunk = text.slice(position, end);
    if (chunk) {
      segments.push({
        text: chunk,
        bold: open.some((tag) => tag.name === 'b'),
        italic: open.some((tag) => tag.name === 'i'),
        color: open.filter((tag) => tag.color).at(-1)?.color ?? null,
      });
    }
  };

  for (const match of text.matchAll(TAG)) {
    const [tag, closing, name, color] = match;
    const index = match.index;
    if (closing) {
      if (open.at(-1)?.name !== name) continue;
      push(index);
      open.pop();
    } else if (name === 'span' ? color && isColor(color) : !color) {
      push(index);
      open.push({ name, color: color && isColor(color) ? color : null });
    } else {
      continue;
    }
    position = index + tag.length;
  }
  push(text.length);
  return segments;
}

// A new sentence starts with a capital, so "Vol. 2" stays together. Common abbreviations are skipped too.
const SENTENCE_END = /(?<!\b(?:Vol|No|St|Mr|Mrs|Dr|vs))[.!?…]+(?=\s+\p{Lu})/gu;

/** Groups the segments into sentences, keeping the styles of a tag that spans a boundary. */
export function splitSentences(segments: RichTextSegment[]): RichTextSegment[][] {
  const full = segments.map((segment) => segment.text).join('');
  const ends = [...full.matchAll(SENTENCE_END)].map((match) => match.index + match[0].length);
  const sentences: RichTextSegment[][] = [];
  let start = 0;
  for (const end of [...ends, full.length]) {
    let offset = 0;
    const sentence = segments.flatMap((segment) => {
      const text = segment.text.slice(Math.max(start - offset, 0), Math.max(end - offset, 0));
      offset += segment.text.length;
      return text ? [{ ...segment, text }] : [];
    });
    if (sentence.some((segment) => segment.text.trim())) sentences.push(sentence);
    start = end;
  }
  return sentences;
}
