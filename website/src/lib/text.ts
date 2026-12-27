export const text = (body: string, type = 'plain') =>
  new Response(body, { headers: { 'Content-Type': `text/${type}; charset=utf-8` } });
