# Chạy dự án trên máy dev

Hướng dẫn khởi động và tắt đầy đủ Cassin trên máy dev: RabbitMQ (Docker), backend (Spring Boot) và frontend (Angular). Cách tạo database lần đầu và danh sách biến môi trường xem ở [README](../README.md#chạy-dự-án).

Các lệnh viết cho **PowerShell** (terminal mặc định của VS Code trên Windows). Lệnh nào chỉ chạy được trên PowerShell thì có ghi chú. Mọi đường dẫn tính từ thư mục gốc của repo.

## Yêu cầu

| Thành phần     | Phiên bản            | Ghi chú                                          |
| -------------- | -------------------- | ------------------------------------------------ |
| JDK            | 21                   |                                                  |
| Maven          | 3.9+                 |                                                  |
| Node.js        | 22.22.3+ hoặc 24.15+ |                                                  |
| PostgreSQL     | 16+                  | Cài trực tiếp trên máy, đã tạo database `cassin` |
| Docker Desktop | bản mới              | Chỉ dùng để chạy RabbitMQ                        |

## Địa chỉ và tài khoản

| Dịch vụ             | Địa chỉ                | Tài khoản mặc định                                                    |
| ------------------- | ---------------------- | --------------------------------------------------------------------- |
| Web (frontend)      | http://localhost:4200  | Quản trị: `admin@cassin.local` / `admin-dev-#123#@`. Học viên tự đăng ký |
| API (backend)       | http://localhost:8080  |                                                                       |
| RabbitMQ (quản trị) | http://localhost:15672 | `cassin` / `cassin`                                                   |
| PostgreSQL          | `localhost:5432`       | `cassin` / `cassin`                                                   |

Các tài khoản trên chỉ dành cho máy dev. Khi deploy phải đổi bằng biến môi trường.

## Khởi động

### 1. Kiểm tra trước khi chạy

- **Docker Desktop** phải đang chạy. Nếu chưa, mở từ Start menu hoặc chạy `docker desktop start`, rồi đợi khoảng 30 giây.
- **PostgreSQL** phải đang chạy. Dịch vụ này thường tự bật cùng Windows.

### 2. RabbitMQ

```powershell
docker compose up -d rabbitmq
docker compose ps
```

Đợi đến khi cột `STATUS` hiện `(healthy)`, thường mất 15–30 giây. Lần đầu chạy, Docker sẽ tải image `rabbitmq:4-management` (khoảng 1 phút).

### 3. Backend (terminal 1)

```powershell
cd backend
mvn spring-boot:run
```

Bí mật trên máy (vd. `CLOUDINARY_URL` để đổi ảnh đại diện) đặt trong file `backend/.env`. File này đã bị `.gitignore`, không bao giờ bị commit. Lần đầu tạo từ file mẫu rồi điền giá trị:

```powershell
Copy-Item backend\.env.example backend\.env
```

Mỗi dòng có dạng `TÊN=giá trị`, không có dấu ngoặc kép. Sửa file xong thì chạy lại backend. Biến môi trường đặt bằng `$env:` vẫn được ưu tiên hơn giá trị trong file.

Backend sẵn sàng khi log in ra dòng `Started CassinApplication`. Lần chạy đầu, Flyway tự tạo bảng và dữ liệu mẫu. Giữ nguyên terminal này trong lúc làm việc.

### 4. Frontend (terminal 2)

```powershell
cd frontend
npm install
npm start
```

`npm install` chỉ cần chạy lần đầu hoặc khi `package.json` thay đổi. `ng serve` chuyển mọi request `/api/*` sang backend ở cổng 8080, nên không cần cấu hình CORS.

Mở http://localhost:4200 để dùng ứng dụng.

## Tắt

Tắt theo thứ tự ngược với lúc khởi động:

1. **Frontend:** ở terminal 2, nhấn `Ctrl + C` rồi gõ `Y` nếu được hỏi.
2. **Backend:** ở terminal 1, nhấn `Ctrl + C` rồi gõ `Y` nếu được hỏi.
3. **RabbitMQ:**
   ```powershell
   docker compose stop rabbitmq
   ```
   `stop` giữ lại container, nên lần sau khởi động nhanh hơn. `docker compose down` thì xóa container. Message trong queue vẫn còn trong cả hai trường hợp, vì nằm ở volume `rabbitmq-data`.
4. **Docker Desktop** (tùy chọn): `docker desktop stop`. Lệnh này dừng luôn container của các dự án khác đang chạy trong Docker.
5. **Kiểm tra** (chỉ PowerShell), nếu không in ra gì nghĩa là backend và frontend đã tắt hết:
   ```powershell
   Get-NetTCPConnection -LocalPort 8080,4200 -State Listen -ErrorAction SilentlyContinue
   ```

## Các chế độ chạy khác

| Trường hợp                           | Cách chạy                                                                                                                                                                                                                                                |
| ------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Không có Docker                      | Bỏ bước RabbitMQ. Chạy backend bằng `$env:RABBIT_ENABLED="false"; mvn spring-boot:run` (Git Bash: `RABBIT_ENABLED=false mvn spring-boot:run`). Huy hiệu khi đó được xét bằng `@Async` trong app, xem [rabbitmq.md](../backend/docs/rabbitmq.md#bật--tắt) |
| Chỉ xem giao diện, không cần backend | Trong `frontend`, chạy `npm run start:mock`. Dữ liệu lưu trong `localStorage` của trình duyệt                                                                                                                                                            |

## Xử lý sự cố

| Hiện tượng                                                         | Nguyên nhân                                                  | Cách xử lý                                                                                                       |
| ------------------------------------------------------------------ | ------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------- |
| Backend liên tục in `AmqpConnectException: Connection refused`     | RabbitMQ chưa chạy. Backend vẫn lên nhưng không cấp huy hiệu | Chạy `docker compose up -d rabbitmq`, hoặc chạy backend với `RABBIT_ENABLED=false`                               |
| `failed to connect to the docker API ... dockerDesktopLinuxEngine` | Docker Desktop chưa bật                                      | `docker desktop start`, đợi khoảng 30 giây                                                                       |
| `docker pull` / `docker compose up` báo `failed to copy ... EOF`   | Mạng làm đứt kết nối tới CDN của Docker Hub                  | Đổi mạng, hoặc tải qua mirror của Google rồi đặt lại tên image (xem bên dưới)                                    |
| Cổng 8080 hoặc 4200 đã bị chiếm                                    | Lần chạy trước chưa tắt hẳn                                  | Tìm tiến trình bằng `Get-NetTCPConnection -LocalPort 8080 -State Listen`, rồi `Stop-Process -Id <OwningProcess>` |

Tải image RabbitMQ qua mirror khi Docker Hub lỗi:

```powershell
docker pull mirror.gcr.io/library/rabbitmq:4-management
docker tag mirror.gcr.io/library/rabbitmq:4-management rabbitmq:4-management
docker compose up -d rabbitmq
```

Muốn mọi lệnh `docker pull` đều đi qua mirror: vào Docker Desktop → Settings → Docker Engine, thêm `"registry-mirrors": ["https://mirror.gcr.io"]` vào JSON, rồi bấm Apply & Restart.
