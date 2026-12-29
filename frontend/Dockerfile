FROM node:24.22.1-alpine AS build
WORKDIR /app
COPY package.json package-lock.json .npmrc ./
RUN npm ci
COPY . .
# Vite writes both into the bundle, so a change needs a new build.
ARG VITE_ARGUSLOG_DSN
ARG VITE_APP_RELEASE
RUN npm run build

FROM nginx:1.30.9-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
