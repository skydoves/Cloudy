const fence = /^ {0,3}(`{3,}|~{3,})/;

/** Applies `change` to the text around code blocks, and leaves the code as it is. */
export function outsideCode(source, change) {
  const parts = [];
  let text = [];
  let open;
  const flush = () => {
    if (text.length) parts.push(change(text.join('\n')));
    text = [];
  };
  for (const line of source.split('\n')) {
    const mark = line.match(fence)?.[1];
    if (open) {
      parts.push(line);
      if (mark?.startsWith(open) && line.trim() === mark) open = undefined;
    } else if (mark) {
      flush();
      parts.push(line);
      open = mark;
    } else {
      text.push(line);
    }
  }
  flush();
  return parts.join('\n');
}

/**
 * Turns links to content files, such as `../effects/backdrop-blur.md#shape`, and to headings of the
 * page itself into what `href` returns for the id and the hash of the target. A picture, such as
 * `../../public/pictures/texture.png`, becomes what `file` returns for its path in `public/`.
 */
export function linkPages(source, id, href, file) {
  return outsideCode(source, (text) =>
    text.replace(/\]\((?![a-z]+:)(?:([^)#\s]+)\.md)?(#[^)\s]+)?\)/g, (_, path, hash = '') => {
      const target = path ? new URL(path, `file:///${id}`).pathname.slice(1) : id;
      return `](${href(target, hash)})`;
    }).replace(/\]\((?:\.\.\/)+public\/([^)\s]+)(\s+"[^"]*")?\)/g, (_, path, title = '') => `](${file(path)}${title})`),
  );
}
