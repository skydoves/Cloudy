import type { APIRoute } from 'astro';
import { allDocs, markdown } from '../lib/docs';
import { text } from '../lib/text';

export async function getStaticPaths() {
  return (await allDocs()).map((doc) => ({ params: { slug: doc.id }, props: { doc } }));
}

export const GET: APIRoute = ({ props }) => text(markdown(props.doc), 'markdown');
