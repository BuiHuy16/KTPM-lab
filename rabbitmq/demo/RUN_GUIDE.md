# Hướng dẫn chạy bài thực hành Publisher–Subscriber với RabbitMQ

## 1. Yêu cầu môi trường

- JDK 21
- Maven
- Docker Desktop và Docker Compose
- RabbitMQ 4 Management

Toàn bộ bài thực hành sử dụng dữ liệu đăng ký môn giả lập,
không sử dụng cơ sở dữ liệu, REST API hoặc dịch vụ email thực tế.
Các message được truyền nhận qua RabbitMQ thật.

Chạy các lệnh trong thư mục `rabbitmq/demo`.

## 2. Khởi động hệ thống

Khởi động RabbitMQ:

```sh
docker compose up -d
docker compose ps
```

Build project:

```sh
mvn clean package
```

Thông tin kết nối:

- AMQP: localhost:5672
- Management UI: http://localhost:15672
- Username: guest
- Password: guest

Các biến môi trường có thể cấu hình:

- `RABBITMQ_HOST`
- `RABBITMQ_PORT`
- `RABBITMQ_USER`
- `RABBITMQ_PASSWORD`

## 3. Các lệnh của Publisher

| Lệnh | Chức năng |
| --- | --- |
| `publish <studentId> <courseId> <credits>` | Gửi thông báo đăng ký môn mới |
| `list` | Hiển thị các sự kiện đã gửi trong phiên hiện tại |
| `resend <eventId>` | Gửi lại thông báo với cùng eventId |
| `quit` | Thoát chương trình |

Đơn giá học phí: 500.000 VNĐ/tín chỉ.

Mỗi terminal phải được mở tại thư mục `rabbitmq/demo`.

Trước khi thực hiện câu tiếp theo, dừng các chương trình Java
của câu trước bằng Ctrl+C. Giữ RabbitMQ hoạt động.

Nếu chạy lại thực nghiệm, kiểm tra các queue liên quan trong
Management UI để tránh message tồn đọng từ lần chạy trước.
Chỉ purge message cũ của queue thực nghiệm khi không còn
consumer đang hoạt động.

## Câu 1 — Separate Queue (Fanout)

### Khởi động chương trình

Mở 4 terminal và chạy lần lượt:

Terminal 1 — Email:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.EmailSubscriber' '-Dexec.args=separate'
```

Terminal 2 — Học phí:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=separate'
```

Terminal 3 — Thời khóa biểu:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TimetableSubscriber' '-Dexec.args=separate'
```

Terminal 4 — Publisher:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=separate'
```

Đảm bảo cả ba subscriber đã sẵn sàng nhận message trước khi
gửi thông báo.

### Dữ liệu thực nghiệm

Nhập vào terminal Publisher:

```text
publish SV001 INT3117 3
```

### Kết quả dự kiến

Cả ba subscriber đều nhận và ACK cùng một eventId.

| Subscriber | Kết quả |
| --- | --- |
| Email | Mô phỏng gửi email cho SV001 |
| Học phí | Cộng 1.500.000 VNĐ |
| Thời khóa biểu | Thêm môn INT3117 |

Exchange: `registration.events`.

Các queue:

- `registration.email`
- `registration.tuition`
- `registration.timetable`

Ảnh minh chứng: Hình 1–4 trong README.md.

## Câu 2 — Shared Queue (Competing Consumers)

### Khởi động chương trình

Dừng cả bốn chương trình của câu 1.

Terminal 1 — Email:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.EmailSubscriber' '-Dexec.args=shared'
```

Terminal 2 — Học phí:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=shared'
```

Terminal 3 — Thời khóa biểu:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TimetableSubscriber' '-Dexec.args=shared'
```

Terminal 4 — Publisher:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=shared'
```

### Dữ liệu thực nghiệm

Nhập lần lượt vào terminal Publisher:

```text
publish SV001 INT3117 3
publish SV001 INT3306 3
publish SV001 INT3405 3
publish SV001 INT2204 3
publish SV001 INT2215 3
publish SV001 INT2208 3
```

### Kết quả thực nghiệm

| Subscriber | Các môn nhận được | Số message |
| --- | --- | --- |
| Email | INT3117, INT2204 | 2 |
| Học phí | INT3306, INT2215 | 2 |
| Thời khóa biểu | INT3405, INT2208 | 2 |
| Tổng | | 6 |

Trong lần thực nghiệm, mỗi subscriber nhận 2 message.
Học phí chỉ cộng 3.000.000 VNĐ và thời khóa biểu chỉ có 2 môn.

Cả ba subscriber cùng consume queue `registration.shared`,
được binding vào exchange `registration.events.shared`.

Mỗi message được một consumer nhận và xử lý trong điều kiện
hoạt động bình thường. Thứ tự và số lượng message phân phối
cho từng consumer có thể khác giữa các lần chạy.

Ảnh minh chứng: Hình 5–8 trong README.md.

## Câu 3 — Message Reliability

Câu 3 sử dụng exchange và queue riêng cho hai kịch bản.

| Kịch bản | Exchange | Queue |
| --- | --- | --- |
| BEFORE | `registration.reliability.before` | `registration.tuition.before` |
| AFTER | `registration.reliability.after` | `registration.tuition.after` |

Dừng cả bốn chương trình của câu 2.
Chỉ sử dụng hai terminal cho câu 3.

### BEFORE — Sử dụng queue tạm thời

Queue được cấu hình:

- `durable=false`
- `exclusive=true`
- `autoDelete=true`

Bước 1: Khởi động Học phí tại Terminal 1:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=before'
```

Khi xuất hiện trạng thái Waiting, nhấn Ctrl+C để tắt Học phí.

Bước 2: Truy cập RabbitMQ Management UI, chọn Queues and
Streams và kiểm tra queue `registration.tuition.before`
đã biến mất.

Bước 3: Khởi động Publisher tại Terminal 2:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=before'
```

Giữ Học phí ở trạng thái tắt, nhập 5 yêu cầu đăng ký môn
vào terminal Publisher:

```text
publish SV001 INT3117 3
publish SV001 INT3306 3
publish SV001 INT3405 3
publish SV001 INT2204 3
publish SV001 INT2215 3
```

Chụp ảnh Publisher và danh sách queue trên Management UI.

Bước 4: Khởi động lại Học phí tại Terminal 1:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=before'
```

Kết quả: Học phí không nhận lại được thông báo nào trong
5 thông báo đã gửi vì queue đã bị xóa khi subscriber
ngắt kết nối.

Publisher vẫn ghi log PUBLISHED nhưng điều đó không đảm bảo
message đã được chuyển đến một queue.

Ảnh minh chứng: Hình 9–11 trong README.md.

### AFTER — Sử dụng queue bền vững

Dừng cả Publisher và Học phí của kịch bản BEFORE.

Queue AFTER được cấu hình:

- `durable=true`
- `autoDelete=false`
- Persistent message (`deliveryMode=2`)
- Manual ACK

Kiểm tra queue `registration.tuition.after` không còn
message tồn đọng từ lần chạy trước.

Bước 1: Chỉ khởi động Publisher tại Terminal 2:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=after'
```

Publisher tạo queue durable và binding trước khi gửi message.

Chưa khởi động Học phí tại Terminal 1.

Bước 2: Nhập 5 yêu cầu đăng ký môn:

```text
publish SV001 INT3117 3
publish SV001 INT3306 3
publish SV001 INT3405 3
publish SV001 INT2204 3
publish SV001 INT2215 3
```

Bước 3: Kiểm tra queue `registration.tuition.after`
trên Management UI.

| Thuộc tính | Giá trị |
| --- | --- |
| Ready | 5 |
| Unacked | 0 |
| Total | 5 |

Chụp ảnh queue trước khi bật Học phí.

Bước 4: Khởi động Học phí tại Terminal 1:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=after'
```

Kết quả: Học phí nhận và ACK đủ 5 message.

| Môn học | Học phí cộng thêm | Tổng học phí (VNĐ) |
| --- | ---: | ---: |
| INT3117 | 1.500.000 | 1.500.000 |
| INT3306 | 1.500.000 | 3.000.000 |
| INT3405 | 1.500.000 | 4.500.000 |
| INT2204 | 1.500.000 | 6.000.000 |
| INT2215 | 1.500.000 | 7.500.000 |

Sau khi xử lý và ACK, số message Ready trở về 0.

Ảnh minh chứng: Hình 12–14 trong README.md.

### So sánh kết quả

| Tiêu chí | BEFORE | AFTER |
| --- | --- | --- |
| Số message gửi | 5 | 5 |
| Số message nhận lại | 0 | 5 |
| Số message bị mất | 5 | 0 |
| Tổng học phí | 0 VNĐ | 7.500.000 VNĐ |

Thực nghiệm này kiểm tra khả năng giữ message khi subscriber
ngừng hoạt động, không kiểm tra việc khởi động lại broker.

## Câu 4 — Extensibility

Dừng cả hai chương trình của câu 3.

Bổ sung StatisticsSubscriber mà không thay đổi mã nguồn
RegistrationPublisher.

### Khởi động chương trình

Terminal 1 — Thống kê sĩ số:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.StatisticsSubscriber'
```

Terminal 2 — Publisher:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=separate'
```

### Dữ liệu thực nghiệm

```text
publish SV001 INT3117 3
publish SV002 INT3117 3
publish SV003 INT3306 3
```

### Kết quả thực nghiệm

| Môn học | Sinh viên đăng ký | Sĩ số |
| --- | --- | ---: |
| INT3117 | SV001, SV002 | 2 |
| INT3306 | SV003 | 1 |

StatisticsSubscriber nhận và ACK đủ 3 thông báo.

Sĩ số được tính theo số studentId duy nhất của từng courseId
và được lưu trong bộ nhớ tiến trình.

Subscriber mới sử dụng queue `registration.statistics`,
binding vào exchange `registration.events` hiện có.

Trong RabbitMQ Management UI, chọn Exchanges,
sau đó chọn `registration.events` và kiểm tra các binding:

- `registration.email`
- `registration.tuition`
- `registration.timetable`
- `registration.statistics`

Không cần sửa RegistrationPublisher để bổ sung subscriber mới.
Không sử dụng chế độ shared cho StatisticsSubscriber.

Ảnh minh chứng: Hình 15–17 trong README.md.

## Câu 5 — Idempotency

Dừng cả hai chương trình của câu 4.

Câu 5 sử dụng exchange và queue riêng cho hai kịch bản.

| Kịch bản | Exchange | Queue |
| --- | --- | --- |
| BEFORE | `registration.idempotency.before` | `registration.tuition.idempotency.before` |
| AFTER | `registration.idempotency.after` | `registration.tuition.idempotency.after` |

### BEFORE — Chưa chống trùng

Terminal 1 — Học phí:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=g5-before'
```

Terminal 2 — Publisher:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=g5-before'
```

Nhập vào terminal Publisher:

```text
publish SV001 INT3117 3
```

Sao chép eventId vừa được tạo, sau đó nhập:

```text
resend <eventId>
```

Thay `<eventId>` bằng mã thực tế của thông báo vừa gửi.

Không sử dụng publish lần thứ hai vì lệnh publish sẽ tạo
eventId mới.

Kết quả:

| Lần nhận | Duplicate | Tiền cộng thêm | Tổng học phí |
| --- | --- | ---: | ---: |
| 1 | false | 1.500.000 | 1.500.000 |
| 2 | true | 1.500.000 | 3.000.000 |

Cả hai message đều được ACK nhưng học phí bị cộng trùng.

Ảnh minh chứng: Hình 18–19 trong README.md.

### AFTER — Có chống trùng

Dừng cả hai chương trình của kịch bản BEFORE.

Terminal 1 — Học phí:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=g5-after'
```

Terminal 2 — Publisher:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=g5-after'
```

Nhập:

```text
publish SV001 INT3117 3
```

Sao chép eventId mới và nhập:

```text
resend <eventId>
```

Kết quả:

| Lần nhận | Duplicate | Tiền cộng thêm | Tổng học phí |
| --- | --- | ---: | ---: |
| 1 | false | 1.500.000 | 1.500.000 |
| 2 | true | 0 | 1.500.000 |

Subscriber sử dụng HashSet lưu các eventId đã xử lý.
Khi nhận lại eventId trùng, subscriber không cộng thêm
học phí nhưng vẫn manual ACK.

Không khởi động lại Học phí giữa hai lần gửi message.

HashSet và tổng học phí chỉ tồn tại trong bộ nhớ tiến trình.
Khởi động lại subscriber sẽ làm mất trạng thái đã lưu.

Ảnh minh chứng: Hình 20–21 trong README.md.

## 4. Kiểm thử tự động

Chạy kiểm thử thông thường:

```sh
mvn clean test
```

Kiểm thử với RabbitMQ thật bằng PowerShell:

```powershell
$env:RUN_RABBITMQ_IT='true'
mvn test
```

Hoặc Bash:

```bash
RUN_RABBITMQ_IT=true mvn test
```

Các kiểm thử bao gồm:

- Phân phối message qua queue riêng và queue chung.
- Truyền nhận JSON và manual ACK.
- Khả năng giữ message khi subscriber ngừng hoạt động.

Kiểm thử sử dụng queue và exchange riêng để hạn chế ảnh hưởng
đến dữ liệu thực nghiệm.

Kết quả kiểm thử cuối cùng với RabbitMQ thật:

- Tests run: 4
- Failures: 0
- Errors: 0
- Skipped: 0
- BUILD SUCCESS

## 5. Dừng hệ thống

Dừng các chương trình Java bằng Ctrl+C.

Dừng RabbitMQ:

```sh
docker compose down
```

## 6. Tài liệu và minh chứng

- [Báo cáo kết quả thực nghiệm](./README.md)
- [Thư mục ảnh minh chứng](./evidences/)