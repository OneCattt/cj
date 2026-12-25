FROM node:22-alpine AS builder
WORKDIR /repo
RUN corepack enable && corepack prepare pnpm@10.32.1 --activate
COPY pnpm-workspace.yaml package.json pnpm-lock.yaml* ./
COPY packages/shared/package.json packages/shared/package.json
COPY apps/workspace/package.json apps/workspace/package.json
RUN pnpm install --filter @cj/workspace...
COPY packages/shared packages/shared
COPY apps/workspace apps/workspace
RUN pnpm --filter @cj/shared build && pnpm --filter @cj/workspace build

FROM nginx:1.27-alpine
COPY --from=builder /repo/apps/workspace/dist /usr/share/nginx/html
RUN printf 'server {\n  listen 80;\n  root /usr/share/nginx/html;\n  index index.html;\n  location / { try_files $uri $uri/ /index.html; }\n}\n' > /etc/nginx/conf.d/default.conf
EXPOSE 80
