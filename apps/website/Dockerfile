FROM node:22-alpine AS builder
WORKDIR /repo
RUN corepack enable && corepack prepare pnpm@10.32.1 --activate
COPY pnpm-workspace.yaml package.json pnpm-lock.yaml ./
COPY packages/shared/package.json packages/shared/package.json
COPY apps/website/package.json apps/website/package.json
RUN pnpm install --frozen-lockfile --filter @cj/website...
COPY packages/shared packages/shared
COPY apps/website apps/website
RUN pnpm --filter @cj/shared build && pnpm --filter @cj/website build

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production
ENV NODE_OPTIONS="--max-old-space-size=512"
COPY --from=builder /repo/apps/website/.next/standalone ./
COPY --from=builder /repo/apps/website/.next/static ./apps/website/.next/static
EXPOSE 3000
CMD ["node", "apps/website/server.js"]
