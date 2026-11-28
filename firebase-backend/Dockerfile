FROM node:22-bookworm-slim
ENV NODE_ENV=production RDX_BIND_ADDRESS=0.0.0.0
WORKDIR /srv/rdx
COPY package.json package-lock.json ./
RUN npm ci --omit=dev --no-audit --no-fund
COPY finance.mjs index.mjs server.mjs ./
USER node
EXPOSE 8081
CMD ["node", "server.mjs"]
