import { allDocs, markdown } from '../lib/docs';
import { text } from '../lib/text';

export const GET = async () => text((await allDocs()).map(markdown).join('\n---\n\n'));
