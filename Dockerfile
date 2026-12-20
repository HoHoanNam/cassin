# [THÊM] Một image chạy cả frontend lẫn backend (deploy Render, xem docs/deploy.md).
#
#   ① node   : build Angular  → frontend/dist/frontend/browser
#   ② maven  : chép bản build vào backend/src/main/resources/static, đóng gói jar (bỏ qua test)
#   ③ jre    : chỉ chạy jar → image nhỏ, không chứa mã nguồn / node_modules / Maven
#
# Build thử trên máy: docker build -t cassin . && docker run -p 8080:8080 --env-file backend/.env cassin

# ---------- ① Frontend ----------
FROM node:22-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npx ng build --configuration production

# ---------- ② Backend ----------
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app/backend
# Tải thư viện trước, tách riêng một layer: sửa code mà không đổi pom.xml thì không phải tải lại
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /app/frontend/dist/frontend/browser ./src/main/resources/static
RUN mvn -q -B -DskipTests package && cp target/*.jar /app/app.jar

# ---------- ③ Chạy ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S cassin && adduser -S cassin -G cassin
COPY --from=backend /app/app.jar app.jar
USER cassin
# Gói free của Render: 512 MB RAM, CPU yếu. Đo thử với giới hạn 512 MB: app dùng ~450 MB sau khi chạy các trang chính
# (heap ~256 MB, metaspace ~100 MB, phần còn lại là code cache + thread + bộ đệm).
#   MaxRAMPercentage=50        : heap tối đa ~256 MB (thực tế dùng ~170 MB)
#   ReservedCodeCacheSize=48m  : giới hạn vùng chứa mã đã biên dịch (mặc định 240 MB)
#   UseSerialGC                : GC một luồng, ít tốn RAM nhất
#   TieredStopAtLevel=1        : chỉ dùng trình biên dịch C1 → khởi động nhanh hơn rõ trên CPU yếu
#   Xss512k                    : stack mỗi thread nhỏ lại
ENV JAVA_OPTS="-XX:MaxRAMPercentage=50 -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
