import { index } from '../lib/docs';
import { text } from '../lib/text';

export const GET = async () => text(await index());
