# Adaptive Learning Hub

Nền tảng học tập thích ứng tích hợp AI, giúp giảng viên xây dựng khóa học và giúp người học tiếp cận nội dung, bài kiểm tra, bài luận cùng lộ trình học được cá nhân hóa theo năng lực.

## Tính năng nổi bật

### Dành cho người học

- Tham gia khóa học và theo dõi tiến độ theo từng bài học.
- Học với nội dung văn bản hoặc tài liệu PDF, DOCX, PPTX, XLSX và hình ảnh.
- Làm quiz, bài kiểm tra và bài luận; nhận kết quả đánh giá từ AI.
- Nhận lộ trình học cá nhân dựa trên kỹ năng, mức độ thành thạo và kết quả học tập.
- Tìm kiếm ngữ nghĩa, tóm tắt và hỏi đáp trực tiếp trên tài liệu bằng RAG.

### Dành cho giảng viên

- Tạo và quản lý khóa học, mô-đun, bài học và học viên.
- Xây dựng quiz trắc nghiệm hoặc bài luận.
- Trích xuất kỹ năng từ nội dung khóa học bằng AI, duyệt gợi ý và theo dõi độ phủ kỹ năng.
- Theo dõi tiến độ, phân loại năng lực và kết quả của từng học viên.
- Thiết lập chiến lược học tập và bài đánh giá cuối khóa.

### Quản lý nền tảng

- Xác thực JWT, Google OAuth, xác minh email và khôi phục mật khẩu.
- Quản lý người dùng, vai trò, gói dịch vụ, hạn mức lưu trữ và token AI.
- Lưu trữ tài liệu trên Cloudinary hoặc thư mục cục bộ.
- Thanh toán gói dịch vụ qua VNPay.

## Kiến trúc

```mermaid
flowchart LR
    U[Người dùng] --> FE[React + Vite]
    FE --> BE[Spring Boot API]
    BE --> DB[(PostgreSQL + pgvector)]
    BE --> FS[Cloudinary / Local Storage]
    BE --> AI[FastAPI AI Service]
    AI --> GM[Google Gemini]
    AI --> DB
```

| Thành phần | Công nghệ | Cổng mặc định |
| --- | --- | --- |
| `frontend/` | React 18, TypeScript, Vite 6, Material UI, Tailwind CSS | `5173` |
| `backend/` | Java 17, Spring Boot 3.5, Spring Security, JPA, JWT | `8080` |
| `ai-service/` | Python, FastAPI, Gemini, Sentence Transformers | `8000` |
| `database/` | PostgreSQL, pgvector, SQL migrations | `5433` |

## Yêu cầu

- Node.js 20+ và npm
- Java 17+
- Python 3.10+
- PostgreSQL có extension `vector`
- Khóa Google Gemini API
- Tài khoản Cloudinary, SMTP và Google OAuth nếu sử dụng các tích hợp tương ứng

## Cài đặt và chạy cục bộ

### 1. Clone dự án

```bash
git clone https://github.com/trongthuan1306/adaptive-learning-hub.git
cd adaptive-learning-hub
```

### 2. Chuẩn bị cơ sở dữ liệu

Tạo database PostgreSQL và bật pgvector:

```sql
CREATE EXTENSION IF NOT EXISTS vector;
```

Mặc định backend và AI service kết nối tới:

```text
host: localhost
port: 5433
database: aistudyhub_pgvector_test
username: postgres
```

Điều chỉnh kết nối trong `backend/src/main/resources/application.yaml` và `ai-service/.env` cho phù hợp với môi trường của bạn. Các migration SQL nằm trong `backend/src/main/resources/sql/`.

### 3. Chạy AI service

```bash
cd ai-service
python -m venv .venv
```

Kích hoạt môi trường ảo:

```bash
# Windows PowerShell
.\.venv\Scripts\Activate.ps1

# macOS/Linux
source .venv/bin/activate
```

Cài thư viện và tạo cấu hình:

```bash
pip install -r requirements.txt
cp .env.example .env
```

Trên Windows PowerShell, có thể dùng `Copy-Item .env.example .env` thay cho `cp`. Sau đó cập nhật ít nhất các biến sau:

```dotenv
VECTOR_STORE=pgvector
GEMINI_API_KEY=your_gemini_api_key
GEMINI_MODEL=gemini-2.5-flash
PGVECTOR_HOST=localhost
PGVECTOR_PORT=5433
PGVECTOR_DATABASE=aistudyhub_pgvector_test
PGVECTOR_USER=postgres
PGVECTOR_PASSWORD=your_password
SPRING_BOOT_BASE_URL=http://localhost:8080
```

Khởi động dịch vụ:

```bash
uvicorn main:app --reload --port 8000
```

### 4. Chạy backend

Thiết lập các biến môi trường cần thiết:

```dotenv
JWT_SECRET=your_secure_jwt_secret
GOOGLE_CLIENT_ID=your_google_client_id
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USERNAME=your_email
SMTP_PASSWORD=your_app_password
SMTP_FROM_EMAIL=your_email
CLOUDINARY_CLOUD_NAME=
CLOUDINARY_API_KEY=
CLOUDINARY_API_SECRET=
```

Cloudinary có thể để trống khi phát triển; cấu hình mặc định sẽ chuyển sang lưu file cục bộ.

```bash
cd backend

# Windows
.\mvnw.cmd spring-boot:run

# macOS/Linux
./mvnw spring-boot:run
```

Swagger UI: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)

### 5. Chạy frontend

```bash
cd frontend
npm install
npm run dev
```

Mở [http://localhost:5173](http://localhost:5173).

## Kiểm thử và build

```bash
# Backend
cd backend
.\mvnw.cmd test

# AI service
cd ai-service
python -m unittest discover

# Frontend
cd frontend
npm run build
```

## Cấu trúc thư mục

```text
.
├── frontend/      # Giao diện React
├── backend/       # REST API Spring Boot
├── ai-service/    # Xử lý tài liệu, RAG và các tác vụ AI
├── database/      # Script cơ sở dữ liệu
├── docs/          # Tài liệu kỹ thuật và benchmark
└── scripts/       # Script hỗ trợ
```

## Lưu ý bảo mật

- Không commit file `.env`, API key, mật khẩu database hoặc secret JWT.
- Thay toàn bộ thông tin mẫu trước khi triển khai production.
- Dùng secret đủ dài, giới hạn CORS và tắt fallback lưu trữ cục bộ trong production.
- Cấu hình VNPay, OAuth, SMTP và Cloudinary qua biến môi trường hoặc secret manager.

## Giấy phép

Dự án hiện chưa công bố giấy phép mã nguồn. Mọi quyền được bảo lưu bởi chủ sở hữu repository.
