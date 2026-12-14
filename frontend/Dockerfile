ARG NODE_BUILD_IMAGE=node:22-alpine
ARG WEB_RUNTIME_IMAGE=nginx:1.27-alpine
FROM ${NODE_BUILD_IMAGE} AS build
WORKDIR /app

COPY package.json package-lock.json ./

RUN npm ci --prefer-offline

COPY index.html vite.config.js .env.production ./
COPY public public/
COPY src src/

RUN npm run build

FROM ${WEB_RUNTIME_IMAGE}
WORKDIR /usr/share/nginx/html

COPY --from=build /app/dist ./

COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 80

HEALTHCHECK --interval=20s --timeout=5s --retries=3 CMD wget -q -O /dev/null http://127.0.0.1/ || exit 1

CMD ["nginx", "-g", "daemon off;"]
