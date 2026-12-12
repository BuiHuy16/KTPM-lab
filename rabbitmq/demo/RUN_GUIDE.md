# RabbitMQ Publisher–Subscriber — G2 Message Distribution

Yêu cầu: JDK 21, Maven, Docker Compose. Chạy các lệnh tại `rabbitmq/demo`.

```sh
docker compose up -d
mvn clean test
```

`mvn test` chạy mô phỏng 6 event: ở chế độ `separate`, cả ba subscriber đều nhận từng event; ở chế độ `shared`, mỗi event được giao cho một subscriber. Mô phỏng dùng vòng luân phiên cố định để dễ đọc log, còn RabbitMQ phân phối theo consumer đang sẵn sàng. Kiểm tra với broker thật bằng PowerShell: `$env:RUN_RABBITMQ_IT='true'; mvn test`; hoặc Bash: `RUN_RABBITMQ_IT=true mvn test`. Test dùng queue tạm, đọc JSON và ACK.

## Câu 1 — separate (fanout)

Mở bốn terminal, chạy lần lượt mỗi lệnh trong một terminal:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.EmailSubscriber' '-Dexec.args=separate'
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=separate'
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TimetableSubscriber' '-Dexec.args=separate'
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=separate'
```

Trong terminal publisher, nhập `publish SV001 INT101 3`, rồi `publish SV001 MATH101 2`. Từng `eventId` sẽ xuất hiện trong log `[RECEIVED]` và `[ACK]` của cả ba queue `registration.email`, `registration.tuition`, `registration.timetable`.

## Câu 2 — shared (competing consumers)

Dừng bốn tiến trình trên bằng Ctrl+C, mở bốn terminal mới và chạy:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.EmailSubscriber' '-Dexec.args=shared'
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=shared'
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TimetableSubscriber' '-Dexec.args=shared'
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=shared'
```

Nhập nhiều lệnh `publish SV001 INT101 3` để quan sát phân phối. Cả ba chương trình cùng consume queue `registration.shared`; mỗi event chỉ được một subscriber nhận và ACK. Thứ tự chia có thể khác giữa các lần chạy. Vì mỗi subscriber giữ nghiệp vụ G1 riêng, ở chế độ shared chỉ nghiệp vụ của subscriber nhận được event mới chạy. Chế độ này dùng để minh họa competing consumers, không tạo đủ ba kết quả nghiệp vụ cho mỗi event.

Publisher giữ các event trong phiên hiện tại: `list` để xem `eventId`, `resend <eventId>` để gửi lại cùng ID, `quit` để thoát. G1 vẫn xử lý event gửi lại như event mới; chưa có idempotency. Tuition cộng 500.000 VND/tín chỉ theo sinh viên và Timetable giữ danh sách môn trong bộ nhớ tiến trình. Subscriber dùng JSON và manual ACK. Publisher mặc định ở chế độ `separate` nếu không truyền tham số.

Hai chế độ dùng exchange khác nhau để tránh lẫn dữ liệu: `registration.events` và `registration.events.shared` (đều là fanout). AMQP: `localhost:5672`; Management UI: <http://localhost:15672> (guest/guest). Có thể cấu hình `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`. Dừng broker: `docker compose down`.

## Câu 3 — Message Reliability (G3)

Queue Tuition của câu 1 hiện là `registration.tuition` với `durable=true`, `autoDelete=false`. Câu 3 dùng exchange và queue riêng để không ảnh hưởng câu 1–2:

| Kịch bản | Exchange | Queue | Cấu hình |
| --- | --- | --- | --- |
| BEFORE | `registration.reliability.before` | `registration.tuition.before` | `durable=false`, `exclusive=true`, `autoDelete=true` |
| AFTER | `registration.reliability.after` | `registration.tuition.after` | `durable=true`, `autoDelete=false` |

Chạy tại `rabbitmq/demo`:

```sh
docker compose up -d
mvn clean test
```

**BEFORE:** Mở TuitionSubscriber trước để tạo queue và đăng ký consumer:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=before'
```

Khi thấy `Waiting queue=registration.tuition.before`, dừng tiến trình bằng Ctrl+C. Queue auto-delete sẽ biến mất. Ở terminal khác, chạy publisher:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=before'
```

Nhập đúng 5 dòng (mỗi dòng tạo một `eventId`):

```text
publish SV_G3_1 G3_COURSE 3
publish SV_G3_2 G3_COURSE 3
publish SV_G3_3 G3_COURSE 3
publish SV_G3_4 G3_COURSE 3
publish SV_G3_5 G3_COURSE 3
quit
```

Mở lại TuitionSubscriber `before` bằng lệnh trên. Dự kiến: không thấy 5 dòng `[RECEIVED]`, vì queue đã bị xóa khi consumer cuối cùng dừng và không có binding lúc publish. Publisher vẫn log `PUBLISHED` vì fanout exchange nhận message; không đảm bảo đã có queue nhận.

**AFTER:** Dừng TuitionSubscriber. Chạy publisher với `'-Dexec.args=after'` thay cho `before`, nhập cùng 5 dòng trên. Publisher tạo queue durable trước khi gửi, message được đặt `deliveryMode=2` (persistent). Kiểm tra `registration.tuition.after` trong Management UI thấy 5 message Ready. Mở TuitionSubscriber với `'-Dexec.args=after'`. Dự kiến: đủ 5 dòng `[RECEIVED]` và `[ACK]` với cùng `eventId` đã publish; tổng học phí từng sinh viên là 1.500.000 VND. Sau ACK, Ready về 0. Queue AFTER tồn tại qua các lần chạy, nên nếu còn message cũ, kiểm tra hoặc xóa queue `registration.tuition.after` trong Management UI trước khi làm lại để số đếm bắt đầu từ 0.

Test tự động dùng queue/exchange tạm riêng và kiểm tra mất 5 message BEFORE, giữ và ACK đủ 5 message AFTER bằng RabbitMQ thật. PowerShell: `$env:RUN_RABBITMQ_IT='true'; mvn test`; Bash: `RUN_RABBITMQ_IT=true mvn test`.

## Câu 4 — Extensibility (G4)

Muốn thêm chương trình Thống kê sĩ số từng môn, có phải sửa chương trình Đăng ký không? Không. `StatisticsSubscriber` dùng queue riêng `registration.statistics`, binding vào fanout exchange `registration.events`. Publisher vẫn gửi cùng JSON như trước; mỗi subscriber nhận một bản sao. Sĩ số được tính theo `studentId` duy nhất cho từng `courseId` trong bộ nhớ tiến trình. Subscriber ACK thủ công sau khi cập nhật; khởi động lại sẽ bắt đầu đếm từ đầu.

Chạy tại `rabbitmq/demo` với RabbitMQ đang hoạt động. Mở terminal thứ nhất:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.StatisticsSubscriber'
```

Khi thấy `Waiting queue=registration.statistics exchange=registration.events`, mở terminal thứ hai:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=separate'
```

Nhập lần lượt:

```text
publish SV_G4_1 G4_INT101 3
publish SV_G4_2 G4_INT101 3
publish SV_G4_3 G4_MATH101 2
```

Đối chiếu ba `eventId` trong log `[PUBLISHER] PUBLISHED` với `[RECEIVED]`, `[STATISTICS]` và `[ACK]`. Sĩ số `G4_INT101` tăng từ 1 lên 2; `G4_MATH101` là 1. Trong Management UI, queue `registration.statistics` có binding tới `registration.events` và số message Ready trở về 0 sau ACK. Có thể chạy thêm Email, Tuition, Timetable ở chế độ `separate` để thấy chúng vẫn nhận các event này. Không dùng chế độ `shared` cho StatisticsSubscriber.

## Câu 5 — Idempotency (G5)

Một thông báo bị gửi 2 lần: học phí có bị cộng 2 lần không? Sửa thế nào? Kịch bản BEFORE cộng cả hai lần; AFTER dùng `HashSet` lưu `eventId` đã xử lý để bỏ qua lần cộng trùng, nhưng vẫn manual ACK. Hai kịch bản dùng exchange và queue riêng, không nhận dữ liệu từ câu 1–4:

| Kịch bản | Exchange | Queue |
| --- | --- | --- |
| BEFORE | `registration.idempotency.before` | `registration.tuition.idempotency.before` |
| AFTER | `registration.idempotency.after` | `registration.tuition.idempotency.after` |

Chạy tại `rabbitmq/demo` với RabbitMQ đang hoạt động. Ở terminal thứ nhất, chạy subscriber BEFORE:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.subscriber.TuitionSubscriber' '-Dexec.args=g5-before'
```

Ở terminal thứ hai, chạy publisher BEFORE:

```sh
mvn -q exec:java '-Dexec.mainClass=com.example.publisher.RegistrationPublisher' '-Dexec.args=g5-before'
```

Trong publisher, nhập `publish SV_G5 G5_COURSE 3`, sao chép `eventId` từ dòng `[PUBLISHER] PUBLISHED`, rồi nhập `resend <eventId>` với ID vừa nhận. Cả hai dòng publish phải có cùng `eventId`. Subscriber log `duplicate=false` rồi `duplicate=true`, cùng với `[ACK]` cho cả hai; tổng học phí lần lượt là 1.500.000 rồi 3.000.000 VND.

Dừng hai tiến trình bằng Ctrl+C. Lặp lại hai lệnh trên với `'-Dexec.args=g5-after'` ở cả subscriber và publisher, dùng lại thao tác `publish` rồi `resend` với `eventId` mới. Subscriber log `duplicate=false` rồi `duplicate=true`, `amount=0 VND` ở lần trùng, tổng học phí vẫn là 1.500.000 VND và cả hai message đều được ACK.

`HashSet` và tổng học phí chỉ tồn tại trong bộ nhớ subscriber. Trước khi chạy lại, kiểm tra queue G5 trong Management UI và xóa message Ready cũ nếu có; khởi động lại subscriber sẽ xóa trạng thái chống trùng trong bộ nhớ.
