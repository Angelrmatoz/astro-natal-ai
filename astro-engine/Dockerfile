FROM node:24-alpine
WORKDIR /app
RUN corepack enable && corepack prepare pnpm@12.16.1 --activate
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile --prod
COPY src ./src
ENV PORT=3001
ENV ASTRO_ENGINE_HOST=0.0.0.0
EXPOSE 3001
USER node
CMD ["node", "src/server.mjs"]
