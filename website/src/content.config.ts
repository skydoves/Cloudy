import { defineCollection } from 'astro:content';
import { z } from 'astro/zod';
import { pages } from './lib/loader';

export const collections = {
  docs: defineCollection({
    loader: pages(),
    schema: z.strictObject({
      title: z.string(),
      summary: z.string(),
      section: z.enum(['Start', 'Effects', 'Shaders', 'Reference']),
      order: z.number(),
      symbol: z.string().optional(),
      status: z.enum(['stable', 'experimental']).optional(),
    }),
  }),
};
