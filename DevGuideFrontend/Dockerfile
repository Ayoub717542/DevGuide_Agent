# Stage 1: Build the static files
FROM node:22-alpine AS build

WORKDIR /app

# 1. Install dependencies first, so this layer is cached
COPY package.json package-lock.json ./
RUN npm ci

# 2. Vite puts these values into the files at build time
ARG VITE_API_URL=http://localhost:8081
ARG VITE_PADDLE_CLIENT_TOKEN
ARG VITE_PADDLE_ENV=sandbox

# 3. Copy the source code and build
COPY . .
RUN npm run build


# Stage 2: Serve the files with nginx
FROM nginx:alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80
