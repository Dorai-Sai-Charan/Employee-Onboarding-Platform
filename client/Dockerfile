FROM node:20-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
ARG VITE_API_BASE_URL=/api
ARG VITE_AUDIT_API_BASE_URL=/audit-api
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL VITE_AUDIT_API_BASE_URL=$VITE_AUDIT_API_BASE_URL
RUN npm run lint && npm run build
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
RUN sed -i 's#^pid .*#pid /tmp/nginx.pid;#' /etc/nginx/nginx.conf \
    && mkdir -p /var/cache/nginx /tmp/client_temp /tmp/proxy_temp \
    && chown -R 101:101 /etc/nginx /usr/share/nginx/html /var/cache/nginx /var/run /tmp
USER 101
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s CMD wget -qO- http://localhost:8080/healthz | grep -q ok || exit 1
