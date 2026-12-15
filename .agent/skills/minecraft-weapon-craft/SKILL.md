---
name: minecraft-weapon-craft
description: Chuẩn dựng vũ khí 3D Vanilla-HD sắc nét cho Minecraft Fabric 1.21.1 + GeckoLib 4.9.6 (chống thô khối, chống hở khe, chống nhựa, chuẩn góc cầm F1/F5 và thực thể kỹ năng 3D).
---

# MINECRAFT WEAPON CRAFT — CHUẨN VŨ KHÍ 3D SẮC NÉT (ANTI-BLOCKY)

Skill này kế thừa các công cụ có sẵn từ `.agent/skills/minecraft-boss-craft/scripts/` (`vanilla_pbr_tex.py`, `geo_validator.py`, `preview_renderer.py`), nhưng áp đặt bộ luật hình học, thẩm mỹ và kỹ năng khắt khe riêng cho **vũ khí 3D cầm tay** và **thực thể đạn/triệu hồi của vũ khí**.

---

## 1. LUẬT HÌNH HỌC 3D CHỐNG THÔ, CHỐNG HỞ KHE & CHỐNG DẸT (`.geo.json`)

### 1.1. Tỷ lệ & Thiết diện vát cạnh (Bắt buộc)
- **CẤM dựng vũ khí dạng tấm phẳng 2D** và **CẤM dựng thân/lưỡi thành 1 thanh hộp chữ nhật dày đều cục mịch**.
- **Lưỡi kiếm / Đao / Rìu / Thương / Mỏ neo:** Bắt buộc cấu tạo tối thiểu **2–3 lớp độ dày vát cạnh** (nhìn ở `LEFT/RIGHT/TOP VIEW` phải thấy hình thoi/chêm):
  - Sống lưỡi / lõi thân dày nhất ở trục tâm.
  - Mép cắt vát mỏng dần ra rìa sắc bén.
  - **Chóp mũi vũ khí bắt buộc vuốt nhọn thuôn dần thành 1 mũi sắc duy nhất** — CẤM cắt cụt bằng phẳng hoặc để lòi mảnh thép thừa ở đỉnh.
- **Chiều dài chuẩn khi cầm trên tay:**
  - Kiếm đơn / Loan đao Khopesh: `1.9 – 2.2` block.
  - Đại trọng kiếm / Thái đao Odachi / Đại phủ / Đại mỏ neo: `2.3 – 2.5` block.
  - Trường thương / Trường kích / Naginata / Pháp trượng: `2.6 – 3.0` block.

### 1.2. Luật ghép khúc cong đồng trục (Triệt tiêu 100% khe hở xuyên nền)
- Với mọi vũ khí có đường cong (Khopesh, Odachi, Naginata, Lưỡi hái, Mỏ neo):
  - **BẮT BUỘC dựng theo chuỗi phân đoạn đồng trục (`segment_0` -> `segment_N`)**: sống kim loại, lõi thân và mép cắt của cùng một khúc phải dùng **CHUNG đường cong và tâm xoay**.
  - Phân đoạn sau bắt buộc **chồng lấn khít vào phân đoạn trước tối thiểu `0.35 – 0.45` unit** ở cả mép trong lẫn mép ngoài -> **0 lỗ hổng hình tam giác, 0 khe hở nhìn xuyên nền ở mọi góc nhìn**.
  - Các lớp kim loại/sống viền phải chạy liền mạch 100% vào mũi/móc đỉnh (cấm đứt cụt giữa chừng).
  - Nếu hai mặt phẳng giao nhau có nguy cơ nhấp nháy (Z-fighting), dịch chênh độ dày trục `Z` nhẹ `0.02 – 0.05` unit.

### 1.3. Luật chi tiết trang trí (Tinh thể, Hoa văn, Phù điêu)
- **Tinh thể / Răng cưa dọc mép lưỡi:** Phải vát góc gọn, xếp khít ôm sát thân lưỡi; **CẤM làm gai dài ngoằng, thưa và xòe thô như xương cá**.
- **Khung chắn & Ngọc lõi:** Viên tinh thể/ngọc lõi nằm **thẳng trục** trong khung rỗng, không xoay xiên lệch lòi cạnh ra ngoài khung; thanh hoa văn vàng/kim loại phải nối liền khối, bẻ góc sạch, không đứt đoạn và không đè che mất viên ngọc lõi.
- **Đối xứng 2 mặt (`FRONT` & `BACK`):** Mọi phù điêu (đầu thú, mặt nạ, biểu tượng), lõi tinh thể và cổ ngữ bắt buộc điêu khắc 3D đầy đủ cả 2 mặt với độ nổi rõ ràng (nhìn `LEFT/RIGHT VIEW` thấy rõ khối mõm/sừng/tầng cánh, cấm làm khối vuông bẹp).

---

## 2. LUẬT TEXTURE VANILLA-HD 2X (CHỐNG NHỰA, CHỐNG NHIỄU, CHỐNG MỜ)

- Bắt buộc tạo bằng `scripts/vanilla_pbr_tex.py` (`AtlasPacker`):
  - Mật độ chuẩn **2px / 1 unit**, per-face UV, 1px gutter, lọc **`Nearest-Neighbor` 100%**.
  - **CẤM** gradient mịn kiểu nhựa, **CẤM** blur, **CẤM** spam nhiễu hạt 1px lộn xộn làm bẩn bề mặt.
  - **Bắt buộc có 3 lớp chiều sâu pixel-art:**
    1. **Baked AO đậm** ở rãnh ghép, hốc lõi tinh thể, khe khăn/dây quấn cán và gốc cánh chắn kiếm.
    2. **Vát cạnh sáng sắc (`Edge Highlight`)** dọc sống kim loại, mép lưỡi cắt và cạnh tinh thể.
    3. **Phân tách vật liệu rõ ràng** (thép/đá tối làm nền tương phản cho vàng cổ và mạch phát sáng).
- **Emissive (`<weapon>_emissive.png` + `AutoGlowingGeoLayer`):**
  - Chỉ phát sáng có chọn lọc (mắt phù điêu, lõi ngọc, dải cổ ngữ, mép năng lượng, chóp tinh thể).
  - Toàn bộ kim loại, đá, gỗ, vải, xích sắt bắt buộc giữ `alpha = 0` để vũ khí có tương phản sắc nét, không bị lóa bệt.

---

## 3. CHUẨN GÓC CẦM `display` TRANSFORMS (ĐẸP NGAY LẦN BUILD ĐẦU)

- **`thirdperson_righthand` / `thirdperson_lefthand`:**
  - Căn theo chuẩn **kiếm Netherite**: thân vũ khí chĩa thẳng về phía trước song song hướng mặt nhân vật nhìn (**CẤM vắt chéo qua ngực/mặt**), nhếch mũi lên nhẹ `10° – 15°` so với phương ngang.
  - Lưỡi cong/mép chém chính bắt buộc quay **xuống dưới / ra phía trước** đúng chiều chém; 2 mặt rộng & phù điêu quay sang trái–phải.
  - Bàn tay nắm đúng tâm cán (`30% – 38%` tính từ chuôi), để lộ gọn chuôi vũ khí phía sau cổ tay.
- **`firstperson_righthand` / `firstperson_lefthand`:**
  - Kích thước to rõ, đầm tay và uy lực (chuẩn tham chiếu `white_tiger_frost_glaive`), tuyệt đối không thu nhỏ bé.
  - Đặt gọn bên mép phải màn hình, hơi chếch 3/4 về phía trước, **không che tâm ngắm (crosshair)**.
- **`gui`, `ground`, `fixed`:** Nằm chéo cân đối, hiển thị trọn vẹn 100% từ chuôi đến chóp trong ô hotbar/kho đồ (không bị cắt đầu đuôi).

---

## 4. CHUẨN KỸ NĂNG, THỰC THỂ 3D & KIẾN TRÚC SERVER/CLIENT

### 4.1. Luật an toàn kiến trúc (Bắt buộc)
- **100% logic chạy Server (`!world.isClient`)**, `0` import `net.minecraft.client.*` ở Server/Item/Entity/Skill.
- Dùng **Server tick manager** cho mọi combo nhiều pha/đếm ngược (**CẤM `Thread.sleep`**), tự dọn sạch state khi người chơi chết/thoát/đổi dimension.
- **CẤM phá block, CẤM đặt block thật/lửa/nước/lava, CẤM tuyệt đối vòng phép thuật dán sàn**.

### 4.2. Luật vũ khí ném / phi ra (Chuẩn Đinh Ba Loyalty — Không mất đồ)
- Không xóa `ItemStack` khỏi kho đồ. Đồng bộ trạng thái `is_thrown = true` + `thrown_entity_id` qua `DataComponentTypes.CUSTOM_DATA` (MC 1.21.1).
- Ở Client Item Renderer: khi `is_thrown == true` -> **return sớm, không render model trên tay** ở `FIRST_PERSON_*` và `THIRD_PERSON_*` (giữ nguyên render ở `GUI`).
- `inventoryTick` ở Server kiểm tra mỗi `5 ticks`: nếu thực thể bay đã biến mất/null -> tự reset `is_thrown = false` chống kẹt mất hình.
- Nếu có dây nối/xích: vẽ bản mảnh `0.035 – 0.05` block bằng 2 mặt phẳng chữ thập (`+`) liên tục mỗi frame, **CẤM vẽ thành dải tia laser to bản**.

### 4.3. Luật thực thể chiêu thức 3D (Mũi tinh thể, Giáo, Kiếm triệu hồi...)
- **CẤM thay thế hiệu ứng vật thể bằng mưa hạt bụi (`DustParticleEffect` dày đặc / `END_ROD` / `ENTITY_EFFECT`).** Khi chiêu thức mô tả vật thể (tinh thể, giáo, kiếm, xích...), phải dựng **Entity 3D GeckoLib thật**.
- **Model thực thể triệu hồi phải tối giản, sắc lạnh, đúng chất liệu:** Ví dụ mũi tinh thể phải là khối pha lê thuần thon nhọn vát cạnh, **CẤM gắn thêm vòng kim loại/đai vàng/gai thừa cục mịch** khiến trông giống đuốc hay pháo hoa.
- **Vật lý rơi & cắm đất chuẩn:**
  - Quỹ đạo lao xéo tự nhiên (`20° – 32°`), đa dạng hóa `scale` (`0.75 – 1.35`) và góc xoay trục dọc (`spin`) giữa từng thực thể để không bị thẳng đơ đều tăm tắp.
  - Khi check va chạm lúc rơi: **CHỈ dừng khi chạm block rắn có collision box thật** (`!state.getCollisionShape(world, pos).isEmpty()`). Bỏ qua cỏ cao, hoa, tuyết mỏng, nước -> **CẤM dừng lơ lửng trên ngọn cỏ**.
  - Khi cắm xuống đất: dịch lún sâu thêm `35% – 45%` chiều dài dọc theo vector rơi để phần mũi cắm ngập thật vào lòng đất; lúc vỡ tan dùng `BlockStateParticleEffect` mảnh vỡ thật kèm âm thanh sắc gọn.

---

## 5. CỔNG KIỂM DUYỆT BẮT BUỘC TRƯỚC KHI TRẢ BÀI (QUALITY GATE)

Trước khi báo hoàn thành bất kỳ vũ khí nào, BẮT BUỘC thực hiện đủ 4 bước sau và **tự sửa ngay nếu phát hiện lỗi**:
1. Chạy `preview_renderer.py` xuất `_hero34.png` và `_6views.png`.
2. **Tự kiểm tra thị giác 7 điểm trên ảnh render:**
   - [ ] Có khe hở/lỗ hổng xuyên nền giữa các khúc cong không?
   - [ ] Bản lưỡi có bị hộp dày cục mịch hay phẳng 2D không?
   - [ ] Chóp mũi có nhọn sắc liền mạch hay bị cắt cụt/lòi mảnh thừa không?
   - [ ] Khung chắn, hoa văn và lõi tinh thể có thẳng trục, không xiên lệch lòi cạnh không?
   - [ ] Răng/gai tinh thể có gọn ôm sát thân (không xòe thô như xương cá) không?
   - [ ] Mặt `FRONT` và `BACK` có đối xứng đầy đủ chi tiết nổi 3D không?
   - [ ] Texture có sạch sắc nét `Nearest-Neighbor` (không nhựa, không mờ, không nhiễu hạt)?
   *(Nếu có bất kỳ mục nào CHƯA ĐẠT -> tự sửa `.geo.json`/texture và render kiểm tra lại trước khi build).*
3. Chạy `geo_validator.py` kèm `--check-server-split src/main/java` bắt buộc đạt **`RESULT: PASS (0 errors)`**.
4. Đồng bộ `resourcepacks_out/` (nếu có) và chạy `.\gradlew.bat build --no-daemon` đạt **`BUILD SUCCESSFUL`** 0 lỗi.

