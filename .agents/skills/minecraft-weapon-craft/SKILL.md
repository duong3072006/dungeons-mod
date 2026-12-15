---
name: minecraft-weapon-craft
description: Quy chuẩn thiết kế, dựng model 3D GeckoLib, texture Vanilla-HD 2X, rigging animation chiến đấu toàn thân (HumanoidModel & First-Person), combo, Guard/Parry và lập trình kỹ năng thực thể 3D chuẩn AAA cho vũ khí trong mod chroniclekeeps (Minecraft Fabric 1.21.1, Java 21, GeckoLib 4.9.6).
---

# MINECRAFT WEAPON CRAFT — QUY CHUẨN MODEL, ANIMATION & KỸ NĂNG VŨ KHÍ (`chroniclekeeps`)

Bắt buộc tuân thủ 100% các tiêu chuẩn dưới đây cho mọi vũ khí (Kiếm Đơn, Katana, Trọng Kiếm, Trường Kích / Đinh Ba, Song Vũ Khí) và mọi thực thể kỹ năng 3D đi kèm trong `chroniclekeeps`.

---

## 1. MÔI TRƯỜNG, KIẾN TRÚC & LUẬT CẤM TUYỆT ĐỐI
- **Stack cố định:** Minecraft Fabric `1.21.1`, Java `21`, GeckoLib `4.9.6`, mod ID `chroniclekeeps`.
- **Cô lập module 100%:**
  - Mỗi vũ khí hoặc bộ vũ khí bắt buộc đặt trong package độc lập (ví dụ: `.../weapon/<nhom>/<weapon_id>/`) bao gồm riêng `Item`, Renderer 3D (`GeoItemRenderer` / `BEWLR`), `AnimController`, các thực thể kỹ năng 3D, Custom Payload Packet và `KeyMapping`.
  - **TUYỆT ĐỐI KHÔNG** chỉnh sửa hay làm ảnh hưởng các Boss, Mob, công trình hoặc vũ khí cũ đã hoàn thiện trong workspace.
- **Tách biệt tuyệt đối Client / Server:**
  - `100%` logic sát thương, cửa sổ nối combo, cooldown, trạng thái Guard/Parry, phá khiên, `I-Frames`, đẩy lùi/hất tung và spawn thực thể kỹ năng chạy trên Server (`!world.isClient`).
  - `0` import `net.minecraft.client.*` trong bất kỳ lớp `Item`, `Entity`, `Skill`, `CombatLogic` hay `Server` nào.
  - Đồng bộ state animation, góc chém và hiệu ứng sang Client qua Custom Payload Packet.
- **LUẬT CẤM TUYỆT ĐỐI (ZERO-TOLERANCE):**
  - **CẤM phá block:** Không dùng `Explosion.DestructionType.BLOCK/DESTROY`, không gọi `setBlockState(AIR)` phá địa hình.
  - **CẤM đặt lửa đốt map:** Không đặt `Blocks.FIRE`; mọi hiệu ứng sét thẩm mỹ bắt buộc gọi `bolt.setCosmetic(true)` trước `spawnEntity`.
  - **CẤM vòng phép phẳng 2D dán sàn & rác hình học:** Không vẽ vòng tròn ma pháp dưới đất, không làm cổng không gian hình oval sọc caro dày thô và không rải mảnh tam giác phẳng xuống mặt sàn. Mọi kỹ năng, vết rách không gian, sóng chém, cột gai hay huyễn ảnh bắt buộc dựng bằng **thực thể 3D GeckoLib thật** hoặc lưới hình học sắc cạnh có chiều sâu.
  - **Hiệu năng 60+ FPS:** Áp dụng `Zero-Allocation Render Loop`, giới hạn hạt vanilla phụ trợ `<= 8–10 hạt/tick` kèm Distance LOD.

---

## 2. QUY CHUẨN HÌNH HỌC 3D VŨ KHÍ GECKOLIB (`.geo.json`)
1. **Rep 1:1 theo 6 góc nhìn trực giao (`FRONT / BACK / LEFT / RIGHT / TOP / BOTTOM VIEW`):**
   - Bề dày sống kiếm, chuôi, chắn tay và lưỡi (`Z/X`) phải cân đối ở `LEFT/RIGHT VIEW`; cấm làm dẹt phẳng kiểu bìa các-tông hoặc khối hộp vuông thô.
2. **Chống hở khe tuyệt đối (`Zero-Gap Overlap`):**
   - Mọi khớp nối (chuôi – chụp đuôi – móc liềm – chắn tay – cánh/đầu linh thú – sống kiếm – lưỡi cắt – vỏ `Saya`) bắt buộc cắm chồng sâu **`overlap >= 0.4` unit**.
3. **Sculpted Voxel Detail & Lớp cắt `Alpha-Cutout`:**
   - Chia phân đoạn cong đa khúc cho lưỡi cong, mũi móc, cánh chắn tay, sừng/đầu linh thú và móc đuôi; tạo tầng nổi 3D rõ ràng.
   - Dùng các mặt phẳng mỏng `0px` (`entityCutoutNoCull`, dịch `0.01F` chống `Z-fighting`) cho các chi tiết rìa năng lượng rách răng cưa, mảnh tinh thể/tro tách rời, ngọn lửa hoặc gai mảnh — tuyệt đối không thay bằng khối hộp dày thô.
4. **Chuẩn Tỷ Lệ & Khóa Điểm Nắm (`Hilt-to-Palm Pivot`) theo hệ vũ khí:**
   - **Kiếm Đơn / Katana (1 tay):** Tổng chiều dài `~1.45–1.60 block`; đặt `pivot (0, 0, 0)` đúng tâm tay phải nắm trên chuôi. Nếu có vỏ kiếm `Saya`, dựng model/bone tách biệt neo bên hông trái (`left_hip`) để rút *Iaido* không xuyên áo.
   - **Trọng Kiếm (2 tay):** Tổng chiều dài `~2.15–2.35 block`; chuôi dài gấp `1.5x–1.6x` kiếm đơn; đặt `pivot (0, 0, 0)` tại nửa trên chuôi (nơi tay phải nắm) để phần chuôi dưới dư đủ cho tay trái bám chặt; lõi sống kiếm dày 3D tạo trọng lượng rõ ràng.
   - **Trường Kích / Đinh Ba (`Polearm / Trident`, 2 tay):** Tổng chiều dài `~2.35–2.55 block`; đặt `pivot (0, 0, 0)` tại vị trí cách đuôi chuôi `30%–35%` tổng chiều dài (tay phải nắm đẩy & xoay lực), phần thân trên đủ dài để tay trái bám trượt ở khoảng cách `0.55–0.70 block` phía trên tay phải.
   - **Quy ước trục chuẩn:** Khi `rightArm = (0°, 0°, 0°)` và `weaponPitch = 0°`, thân vũ khí dựng/hướng thuận theo bàn tay phải và không bao giờ đâm xuyên ống tay áo ở cả First-Person lẫn F5.

---

## 3. TEXTURE VANILLA-HD 2X & EMISSIVE GLOWMASK (`scripts/vanilla_pbr_tex.py`)
Bắt buộc tạo và kiểm soát texture bằng `scripts/vanilla_pbr_tex.py`:
- **Độ phân giải & Lọc pixel:** Chuẩn **`2px / 1 unit`**, `Nearest-Neighbor` 100%. **CẤM blur, CẤM gradient chuyển màu mượt kiểu nhựa, CẤM nhiễu hạt 1px rối mắt.**
- **TẮT hoàn toàn Auto Box Outline (Chống lỗi viền đen bọc hộp):**
  - **CẤM tự động vẽ viền tối 1px bọc kín 4 cạnh của mọi mặt UV.**
  - **Chất liệu Tinh Thể / Lưỡi Năng Lượng / Mép Cắt Sáng (`CRYSTAL`, `FROST`, `ENERGY`):** Tuyệt đối không kẻ viền đen/đậm ở mép ngoài. Cạnh cắt ngoài và chóp vát phải dùng **màu sáng nhất (`edge highlight` vát chéo 1–2 cạnh đón sáng, không đóng khung 4 cạnh trắng hình vuông)**, phần lõi bên trong chuyển sâu qua **4 bậc sắc độ** rõ khối.
  - **Chất liệu Kim Loại / Chắn Tay / Chuôi Da / Sống Kiếm Tối:** Phân cấp 4 bậc sắc độ rõ ràng; chỉ đổ bóng **`AO` theo hướng** (khe khớp, gốc chắn tay, rãnh quấn chuôi, hốc hoa văn) và nhấn `edge highlight` sáng hơn 1 bậc ở gờ nổi — cấm để tối đen bệt màu khi nhìn ban đêm.
- **Phát sáng ban đêm chuẩn GeckoLib 4.9.6 (`<weapon_id>_glowmask.png`):**
  - Xuất đúng file `<weapon_id>_glowmask.png` cạnh texture chính (render qua `GeoRenderLayer` dùng `LightmapTextureManager.MAX_LIGHT_COORDINATE`).
  - Chỉ tô sáng đúng điểm nhấn thật (mép cắt/mũi năng lượng, mảnh tinh thể rời, mắt linh thú trên chắn tay, cổ ngữ).
  - Toàn bộ chuôi da, kim loại tối và sống kiếm hắc diện thạch bắt buộc giữ **`alpha = 0`** để không bị sáng nhựa cả thanh vũ khí.

---

## 4. ĐỘNG HỌC CHIẾN ĐẤU TOÀN THÂN (`HumanoidModel` & FIRST-PERSON RIGGING)
Áp dụng cho toàn bộ `HumanoidModel` Mixin và đồng bộ góc nhìn thứ nhất (`ItemInHandRenderer`):
- **Quy ước trục & Nội suy mượt 60+ FPS:** Tuân thủ thứ tự xoay `Z -> Y -> X` (đổi sang radian bằng `Mth.DEG_TO_RAD`), tính theo `exactTime = tick + partialTick`, dùng đường cong `ease-in-out` / `catmullrom` và chuyển tiếp `Zero-Snap` giữa mọi trạng thái.
- **Chặn xung đột Vanilla:** Khi nhân vật cầm vũ khí của mod và đang ở bất kỳ tư thế/chiêu thức nào, bắt buộc **vô hiệu hóa `setupAttackAnimation` (`attackTime = 0`)** và pose sử dụng mặc định (như pose ném Trident/giơ cung Vanilla) để tránh giật khớp hoặc xuyên thân.
- **5 Quy tắc khóa khớp bắt buộc:**
  1. **Khóa khớp vai & Áo ngoài:** Mỗi khi xoay `body.yRot`, bắt buộc tính lại tọa độ `rightArm.x/z` và `leftArm.x/z` quanh bán kính vai `5.0F`, đồng thời gọi `copyFrom` cho toàn bộ lớp áo ngoài (`rightSleeve`, `leftSleeve`, `jacket`, `leftPants`, `rightPants`).
  2. **Hạ trọng tâm & Thế tấn rộng (`pelvisDropY` + `Wide V-Stance`):** Hạ `pelvisDropY` (`+0.6F` đến `+2.8F`) để bàn chân bám sát đất khi vung mạnh; trong thế thủ/đỡ/tuyệt kỹ, **2 chân bắt buộc mở rộng chữ V (`zRot ±10° đến ±18°`), tuyệt đối không chụm hai chân vào nhau**.
  3. **Bù trừ góc xoay thân (`Body Yaw Compensation`):** Triệt tiêu `body.yRot` trên `head.yRot` để ánh nhìn khóa thẳng mục tiêu. Đặc biệt ở các tư thế **đâm thẳng hoặc chĩa kiếm ra lệnh**, bắt buộc tính bù trừ `body.yRot` cho `rightArm` sao cho trong không gian thế giới, cánh tay phải và toàn bộ lưỡi vũ khí thẳng tắp dọc theo hướng nhìn (`yaw = yHeadRot`), tuyệt đối không bị vẹo lệch sang phải/trái.
  4. **Không che mặt & Giữ khoảng hở thân:** Trong pha nén thế/rút kiếm *Iaido*, tay đặt gọn bên hông sao cho khuôn mặt và đầu luôn thoáng rõ (cấm giơ tay/lưỡi kiếm che ngang mặt). Trong tư thế `Guard`, thân vũ khí giữ cách ngực tối thiểu `0.40 block`.
  5. **Neo tay trái 2 tay (`Left-Hand Grip / Shaft Coupling`):** Với Trọng Kiếm và Trường Kích / Đinh Ba, đồng bộ chặt góc `leftArm` để bàn tay trái luôn bám chính xác lên chuôi dưới hoặc điểm trượt giữa cán trong mọi tư thế 2 tay (`Idle`, `Guard`, `Combo`, `Skill`, `Ult`), không hở tay khỏi cán và không xuyên ngực.
- **Pha trộn bộ pháp khi di chuyển:** Đánh thường khi đang chạy pha **`65%` bộ pháp chân + `35%` `limbSwing`**; khi đứng yên, đỡ đòn hoặc tung tuyệt kỹ dùng **`100%` bộ pháp chân**.

---

## 5. CHUẨN THIẾT KẾ TƯ THẾ, COMBO, GUARD/PARRY & KỸ NĂNG 3D
1. **Các tư thế nền tảng:**
   - **`Idle`:** Chu kỳ thở `40–48 ticks` (`body.xRot ±1.2°`), đúng đặc trưng vũ khí (Kiếm đơn xuôi chếch trước `~35°`; Trọng kiếm 2 tay gác tựa vai phải; Đinh ba 2 tay chĩa chếch lên trước–trái).
   - **`Sprint`:** Thân đổ trước `+18°–22°`; kéo vũ khí xuôi gọn ra **phía sau–ngoài hông phải** (mũi chếch lên hoặc cách mặt đất `>= 0.25 block`), cấm cắm xuyên đất hoặc vướng chân.
   - **`Guard` (Giữ Chuột Phải) & `Perfect Parry`:**
     - Đỡ thường giảm `55%` (Kiếm đơn), `60%` (Đinh ba) hoặc `75%` (Trọng kiếm) sát thương cận chiến phía trước và chặn/chém rụng đạn chậm.
     - **`Perfect Parry` (cửa sổ `6 ticks` đầu):** Miễn `100%` sát thương & đẩy lùi, xoay hất bật vũ khí kèm chớp VFX 3D sắc nét + âm thanh ngân kim loại, làm choáng hoặc phá khiên kẻ địch (`1.2s–3.0s`) và cho phép bấm Chuột Trái lập tức tung đòn **Phản Kích** (`140%–150%` sát thương).
2. **Chuỗi Combo Đánh Thường:**
   - Mỗi đòn đi đủ **4 nhịp**: Lấy đà (`easeOutQuad`) -> Vung cắt (`2–4 ticks`, `easeInExpo`) -> Quá đà (`Overshoot 6°–8°`, trọng kiếm thêm `Hitstop 2–3 ticks` khi trúng đòn) -> Hồi thế (`Zero-Snap`).
   - Kiếm đơn / Katana / Đinh ba: **`5` thức** (cửa sổ nối `0.9s–1.0s`). Trọng kiếm: **`4` thức** hạng nặng (cửa sổ nối `1.2s`, tích hợp phá khiên & hất tung).
   - **Dải kiếm quang (`SlashArcSpec`):** Lưới 3D sắc cạnh 2 lớp (`FULL_BRIGHT`, lõi trắng sáng + thân màu hệ nguyên tố), đồng bộ 100% góc nghiêng và chiều vung của lưỡi kiếm.
3. **Bộ Kỹ Năng (`R`, `G`) & Tuyệt Kỹ (`V` hoặc giữ `Shift + Chuột Phải`, `64–84 ticks`):**
   - Mọi đòn chém khí, phiến kiếm bay, vết rách không gian (khe rạch dài hẹp vuốt nhọn sắc 2 đầu, model 3D tách nổi phía trước khe rách), cột gai băng/nham thạch (xếp hàng thẳng hoặc chữ V, không vòng tròn AoE), huyễn ảnh rồng hay trọng kiếm khổng lồ đều dựng thành **thực thể 3D GeckoLib riêng** có `_glowmask.png`, âm thanh uy lực và bỏ qua sát thương lên chủ nhân.
   - **Camera điện ảnh (tùy chọn cho Tuyệt Kỹ):** Bật/tắt qua config (`enableSkillCutscenes`), bắt buộc có Raycast chống xuyên tường, cho phép hủy ngay bằng `ESC`/`Shift`, và trả mượt góc nhìn + `FOV` về người chơi trước khi kết thúc chiêu.

---

## 6. QUY TRÌNH 4 CỔNG KIỂM TOÁN BẮT BUỘC TRƯỚC KHI BUILD
Không bao giờ báo hoàn thành nếu bỏ qua bất kỳ bước nào sau đây:

1. **Render đối chiếu (`scripts/preview_renderer.py`):**
   - Xuất `_6views.png` (6 góc nhìn trực giao chuẩn) và `_hero34.png` (góc 3/4 + kiểm tra glow ban đêm) cho vũ khí và toàn bộ thực thể kỹ năng 3D.
   - Tự soi bằng mắt đối chiếu với ảnh mẫu: kiểm tra tỷ lệ chiều dài/độ dày lưỡi, vị trí `pivot`, không hở khe khớp, không viền đen bọc khối tinh thể, màu không bệt tối. Nếu lệch -> sửa và render lại ngay.
2. **Kiểm toán hình học & tách Client/Server (`scripts/geo_validator.py`):**
   - Chạy `python scripts/geo_validator.py --check-server-split src/main/java` kèm toàn bộ đường dẫn `.geo.json` của vũ khí và thực thể kỹ năng 3D.
   - Bắt buộc đạt **`RESULT: PASS (0 errors)`**.
3. **Đồng bộ tài nguyên & Soát lỗi F5:**
   - Cập nhật Creative Tab, `vi_vn.json`, `en_us.json`, Loot Table / công thức chế tạo (nếu gắn Boss/Mob) và đồng bộ `resourcepacks_out/` (nếu dự án có).
   - Xác minh in-game ở cả First-Person và F5 đủ 4 góc: không che mặt khi lấy đà, không lệch trục khi đâm/chỉ kiếm, tay trái bám chặt cán (vũ khí 2 tay), `0` vòng phép 2D, mượt `60+ FPS`.
4. **Build xác thực:**
   - Chạy `.\gradlew.bat build --no-daemon`, bắt buộc đạt **`BUILD SUCCESSFUL` với 0 lỗi**.
