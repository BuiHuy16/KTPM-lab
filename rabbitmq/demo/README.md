# Bài thực hành thông báo đăng ký môn dùng RabbitMQ

**Câu 1: Đăng ký 1 môn: Email, Học phí, Thời khóa biểu có đều nhận được thông báo không?**

Có. Trong thực nghiệm, khi sinh viên SV001 đăng ký môn INT3117 với 3 tín chỉ, cả ba chương trình đều nhận được thông báo có cùng mã sự kiện. Email mô phỏng gửi thông báo xác nhận, Học phí cộng 1.500.000 VNĐ và Thời khóa biểu thêm môn INT3117 vào danh sách môn học.

Nguyên nhân là Publisher gửi thông báo vào fanout exchange của RabbitMQ. Exchange phân phối một bản sao của message tới mỗi queue đã được binding. Do mỗi subscriber sử dụng một queue riêng nên cả ba đều nhận và xử lý được thông báo độc lập.

### Ảnh minh chứng

**Hình 1. Publisher gửi thông báo đăng ký môn**

![Publisher](evidences/01-publisher.png)

**Hình 2. Email nhận thông báo**

![Email Subscriber](evidences/02-email.png)

**Hình 3. Học phí nhận thông báo và cập nhật tổng tiền**

![Tuition Subscriber](evidences/03-tuition.png)

**Hình 4. Thời khóa biểu nhận thông báo và thêm môn học**

![Timetable Subscriber](evidences/04-timetable.png)

**Câu 2: Nếu cả 3 chương trình cùng đọc một hàng đợi thì chuyện gì xảy ra? Vì sao?**

Khi cả ba chương trình cùng đọc một hàng đợi, mỗi thông báo chỉ được một chương trình nhận và xử lý trong điều kiện hoạt động bình thường. Trong thực nghiệm, Publisher gửi 6 thông báo đăng ký môn, mỗi chương trình nhận được 2 thông báo khác nhau. Do đó, Email chỉ gửi thông báo cho 2 môn, Học phí chỉ tính tiền của 2 môn và Thời khóa biểu chỉ thêm 2 môn.

Nguyên nhân là RabbitMQ phân phối các message trong cùng một queue giữa những consumer đang hoạt động theo cơ chế Competing Consumers, thay vì gửi một bản sao cho từng consumer. Vì vậy, để cả ba chương trình đều nhận được đầy đủ thông báo, mỗi chương trình cần sử dụng một queue riêng được binding vào fanout exchange.

### Ảnh minh chứng

**Hình 5. Publisher gửi 6 thông báo đăng ký môn**

![Shared Publisher](evidences/05-shared-publisher.png)

**Hình 6. Email nhận 2 thông báo**

![Shared Email](evidences/06-shared-email.png)

**Hình 7. Học phí nhận 2 thông báo**

![Shared Tuition](evidences/07-shared-tuition.png)

**Hình 8. Thời khóa biểu nhận 2 thông báo**

![Shared Timetable](evidences/08-shared-timetable.png)

**Câu 3: Tắt Học phí, đăng ký 5 môn rồi bật lại: Học phí có nhận đủ 5 không? Nếu mất thì sửa thế nào?**

Ở trường hợp BEFORE, chương trình Học phí không nhận được thông báo nào trong 5 thông báo đã gửi. Nguyên nhân là queue được cấu hình `exclusive=true` và `autoDelete=true`, nên khi Học phí ngắt kết nối, queue bị xóa. Các thông báo được gửi trong thời gian này không có queue để lưu giữ.

Để khắc phục, ở trường hợp AFTER, sử dụng queue với `durable=true`, `autoDelete=false`, kết hợp persistent message và manual ACK. Khi Học phí đang tắt, cả 5 thông báo vẫn được lưu trong queue. Sau khi khởi động lại, Học phí nhận và xác nhận đủ 5 thông báo, tổng học phí của sinh viên SV001 là 7.500.000 VNĐ.

### Ảnh minh chứng

#### BEFORE – Sử dụng queue tạm thời

**Hình 9. Publisher gửi 5 thông báo đăng ký môn khi Học phí đang tắt**

![Before Publisher](evidences/09-before-publisher.png)

**Hình 10. Queue registration.tuition.before bị xóa khi Học phí ngắt kết nối**

![Before Queue](evidences/10-before-queue.png)

**Hình 11. Học phí khởi động lại nhưng không nhận được 5 thông báo đã gửi**

![Before Tuition](evidences/11-before-tuition.png)

#### AFTER – Sử dụng queue bền vững

**Hình 12. Publisher gửi 5 thông báo đăng ký môn khi Học phí đang tắt**

![After Publisher](evidences/12-after-publisher.png)

**Hình 13. RabbitMQ lưu giữ 5 thông báo trong queue ở trạng thái Ready**

![After Queue](evidences/13-after-queue.png)

**Hình 14. Học phí khởi động lại, nhận đủ 5 thông báo và cập nhật tổng học phí**

![After Tuition](evidences/14-after-tuition.png)

**Câu 4: Muốn thêm chương trình Thống kê sĩ số từng môn, có phải sửa chương trình Đăng ký không?**

Không cần sửa chương trình Đăng ký. Chỉ cần bổ sung StatisticsSubscriber, tạo queue riêng registration.statistics và binding queue này vào fanout exchange registration.events hiện có.

Trong thực nghiệm, chương trình Đăng ký vẫn gửi thông báo như trước. StatisticsSubscriber nhận và xử lý đủ 3 thông báo, kết quả thống kê môn INT3117 có 2 sinh viên và môn INT3306 có 1 sinh viên.

Điều này thể hiện tính liên kết lỏng (Loose Coupling) của kiến trúc Publisher–Subscriber. Publisher không cần biết có bao nhiêu subscriber đang nhận thông báo, nên có thể bổ sung chức năng mới mà không cần thay đổi chương trình Đăng ký.

### Ảnh minh chứng

**Hình 15. Publisher gửi 3 thông báo đăng ký môn**

![Statistics Publisher](evidences/15-statistics-publisher.png)

**Hình 16. StatisticsSubscriber nhận thông báo và thống kê sĩ số từng môn**

![Statistics Subscriber](evidences/16-statistics-subscriber.png)

**Hình 17. Queue registration.statistics được binding vào exchange hiện có**

![Statistics Binding](evidences/17-statistics-binding.png)

**Câu 5: Một thông báo bị gửi 2 lần: học phí có bị cộng 2 lần không? Sửa thế nào?**

Ở kịch bản BEFORE, khi cùng một thông báo được gửi lại lần thứ hai với cùng `eventId`, chương trình Học phí vẫn cộng tiền thêm một lần nữa. Với môn 3 tín chỉ, lần nhận thứ nhất cộng 1.500.000 VNĐ, lần nhận thứ hai cộng thêm 1.500.000 VNĐ, nên tổng học phí thành 3.000.000 VNĐ.

Ở kịch bản AFTER, chương trình sử dụng `HashSet` trong bộ nhớ để lưu các `eventId` đã xử lý. Khi nhận lại một thông báo có `eventId` trùng, chương trình nhận diện đây là bản sao, không cộng thêm học phí nhưng vẫn manual ACK. Vì vậy, sau hai lần nhận cùng một thông báo, tổng học phí vẫn giữ nguyên 1.500.000 VNĐ.

Cách sửa này giúp đảm bảo tính idempotency cho subscriber Học phí trong phạm vi một lần chạy chương trình. Hạn chế là khi khởi động lại subscriber, danh sách `eventId` đã xử lý trong bộ nhớ sẽ bị mất.

### Ảnh minh chứng

#### BEFORE – Chưa chống trùng

**Hình 18. Publisher gửi một thông báo và gửi lại đúng cùng eventId**

![Idempotency Before Publisher](evidences/18-idempotency-before-publisher.png)

**Hình 19. Học phí nhận hai lần cùng eventId và bị cộng trùng thành 3.000.000 VNĐ**

![Idempotency Before Tuition](evidences/19-idempotency-before-tuition.png)

#### AFTER – Có chống trùng

**Hình 20. Publisher gửi một thông báo và gửi lại đúng cùng eventId**

![Idempotency After Publisher](evidences/20-idempotency-after-publisher.png)

**Hình 21. Học phí phát hiện event trùng, không cộng thêm tiền, tổng vẫn là 1.500.000 VNĐ**

![Idempotency After Tuition](evidences/21-idempotency-after-tuition.png)