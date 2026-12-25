FROM node:22-alpine AS builder
WORKDIR /repo
RUN corepack enable && corepack prepare pnpm@10.32.1 --activate
COPY pnpm-workspace.yaml package.json pnpm-lock.yaml* ./
COPY packages/shared/package.json packages/shared/package.json
COPY apps/admin/package.json apps/admin/package.json
RUN pnpm install --filter @cj/admin...
COPY packages/shared packages/shared
COPY apps/admin apps/admin
RUN pnpm --filter @cj/shared build && pnpm --filter @cj/admin build

FROM nginx:1.27-alpine
COPY --from=builder /repo/apps/admin/dist /usr/share/nginx/html
RUN printf 'server {\n  listen 80;\n  root /usr/share/nginx/html;\n  index index.html;\n  location / { try_files $uri $uri/ /index.html; }\n}\n' > /etc/nginx/conf.d/default.conf
EXPOSE 80
