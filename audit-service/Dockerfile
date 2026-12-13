FROM node:18-alpine
WORKDIR /app
COPY package*.json ./
RUN npm ci --omit=dev
COPY . .
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
USER 10001
EXPOSE 5001
CMD ["node", "server.js"]
ENTRYPOINT ["node","server.js"]
