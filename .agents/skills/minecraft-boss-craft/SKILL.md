---
name: minecraft-boss-craft
description: Quy chuẩn thiết kế, dựng model 3D GeckoLib, texture Vanilla-HD 2X, rigging animation và lập trình Boss/Mob Dungeons chuẩn AAA cho mod chroniclekeeps (Minecraft Fabric 1.21.1, Java 21, GeckoLib 4.9.6).
---

# MINECRAFT BOSS CRAFT — QUY CHUẨN MODEL & KỸ THUẬT BOSS (`chroniclekeeps`)

Bắt buộc tuân thủ 100% các tiêu chuẩn dưới đây cho mọi Boss, Mini-boss, Mob hầm ngục và thực thể kỹ năng 3D trong `chroniclekeeps`.

---

## 1. MÔI TRƯỜNG & KIẾN TRÚC KỸ THUẬT (BẮT BUỘC)
- **Stack:** Minecraft Fabric `1.21.1`, Java `21`, GeckoLib `4.9.6`, mod ID `chroniclekeeps`.
- **Tách biệt tuyệt đối Client / Server:**
  - `100%` logic AI, sát thương, cooldown, phase chuyển dạng, spawn thực thể kỹ năng và hiệu ứng chiến đấu chạy trên Server (`!world.isClient`).
  - `0` import `net.minecraft.client.*` trong bất kỳ lớp `Entity`, `Goal`, `Skill`, `Item` hay `Server` nào.
- **LUẬT CẤM TUYỆT ĐỐI (ZERO-TOLERANCE):**
  - **CẤM phá block** (không `Explosion.DestructionType.BLOCK/DESTROY`, không `setBlockState(AIR)` phá địa hình hầm ngục).
  - **CẤM đặt lửa đốt map** (mọi hiệu ứng sét đánh bắt buộc gọi `bolt.setCosmetic(true)` trước `spawnEntity`; cấm đặt `Blocks.FIRE`).
  - **CẤM vòng phép thuật dán sàn phẳng 2D** (mọi kỹ năng cảnh báo/tấn công phải dùng **thực thể 3D GeckoLib thật** hoặc chuỗi particle có chiều cao/quỹ đạo rõ ràng).

---

## 2. QUY CHUẨN HÌNH HỌC 3D GECKOLIB (`.geo.json` — CHỐNG THÔ, CHỐNG HỞ KHE)
1. **Rep 1:1 theo bản vẽ 6 góc nhìn (`FRONT / BACK / LEFT / RIGHT / TOP / BOTTOM VIEW`):**
   - Khóa đúng tỷ lệ cơ thể (đầu – thân – chi – cánh – vũ khí/sừng/đuôi) đo trực tiếp từ 6 góc nhìn mẫu.
   - Bề dày 3D (`Z/X`) phải cân đối ở `LEFT/RIGHT/TOP/BOTTOM VIEW`, cấm làm dẹt phẳng kiểu bìa các-tông hoặc phình béo mất dáng.
2. **Chống hở khe tuyệt đối (`Zero-Gap Overlap`):**
   - Mọi khớp nối (cổ–thân, vai–tay, hông–đùi, giáp–thân, gai/sừng/tinh thể–sọ, vũ khí–bàn tay) bắt buộc cắm chồng sâu **`overlap >= 0.4` unit** để khi xoay animation mạnh không bao giờ lộ khe hở xuyên nền.
   - Không có khối bay lơ lửng rời rạc trừ các vật thể có chủ đích ma thuật được gắn bone hoạt ảnh riêng.
3. **Chống thô khối (Sculpted Voxel Detail):**
   - Chia phân đoạn cong đa khúc cho sừng, đuôi, cánh, móng vuốt, cột sống, áo choàng và vũ khí cầm tay; tuyệt đối không dùng 1 khối hộp thô thay cho hình cong.
   - Tạo tầng nổi 3D rõ ràng cho giáp vai, hàm trên–hàm dưới tách được (nếu có hoạt ảnh gầm/cắn), gờ lông mày, hốc mắt và phụ kiện dây xích/pha lê.
4. **Cây Xương Chuẩn Rigging (Bone Hierarchy & Pivot):**
   - Cấu trúc cây chuẩn: `root` -> `body` -> (`chest` -> `neck` -> `head` -> `jaw`, `left_arm` -> `left_forearm` -> `left_hand` -> `held_weapon`, `right_arm` -> ..., `wings`/`cloak`), `pelvis` -> (`left_leg` -> `left_shin`, `right_leg` -> ..., `tail_1` -> `tail_2` -> `tail_3`).
   - Đặt `pivot` chính xác tại tâm khớp xoay thực tế (vai, khuỷu, hông, gối, gốc cổ, gốc hàm) để animation không bị trượt khớp hay đứt rời chi.
   - Đồng bộ `EntityDimensions` (hitbox) và độ cao mắt (`eyeHeight`) khớp thực tế với kích thước model trong game, tránh lỗi boss chìm đất hoặc đánh không tới.

---

## 3. TEXTURE VANILLA-HD 2X & EMISSIVE GLOWMASK (CHỐNG NHỰA)
Sử dụng bắt buộc `scripts/vanilla_pbr_tex.py`:
- **Độ phân giải:** Chuẩn **2px / 1 unit** (`Nearest-Neighbor` 100%, **CẤM blur**, **CẤM gradient mượt kiểu nhựa**, **CẤM nhiễu hạt 1px rối mắt**).
- **Vật liệu phân cấp sáng–tối rõ khối (4 bậc sắc độ):**
  - Mọi mảng kim loại, xương cổ, đá cổ mộ, giáp vàng, vảy rồng đều phải có **edge highlight** sắc cạnh, màu thân có độ sâu và **AO (Ambient Occlusion)** tại khe khớp.
  - Không để texture tối đen bệt màu làm dính khối khi nhìn ban đêm.
- **Phát sáng ban đêm chuẩn GeckoLib 4.9.6 (`_glowmask.png`):**
  - Mắt boss, lõi tinh thể, cổ ngữ năng lượng và vết nứt hồn hỏa phải xuất đúng file hậu tố **`<boss_id>_glowmask.png`** cạnh texture chính (hoặc custom `GeoRenderLayer` dùng `LightmapTextureManager.MAX_LIGHT_COORDINATE`).
  - Toàn bộ vùng không phát sáng (da, giáp, xương, đá) giữ `alpha = 0` trong file glowmask để không làm sáng nhựa cả thân boss.

---

## 4. ANIMATION & HÀNH VI CHIẾN ĐẤU (`.animation.json` + AI)
- **Đủ bộ animation mượt (ease-in-out / catmullrom, không giật cục):**
  - `idle` (thở, nhấp nhô vai/cánh/đuôi tự nhiên), `walk` / `run` (khớp tốc độ di chuyển thực tế), `attack_melee_1/2`, `skill_cast` (có thời gian gồng cảnh báo rõ ràng), `roar` / `phase_transition` (hoặc `cutscene_entrance` nếu là Boss điện/hầm ngục), `death`.
- **Chiêu thức dùng thực thể 3D thật:**
  - Mọi đòn chém khí, đạn năng lượng, gai/tinh thể trồi đất, hàm nanh kẹp hoặc thiên thạch đều ưu tiên dựng thực thể 3D GeckoLib riêng, có `glowmask`, âm thanh uy lực và bỏ qua sát thương lên chính Boss.
- **Tích hợp Loot Table:** Gắn vũ khí/vật phẩm rơi đồ đặc trưng của Boss đúng bảng loot của hầm ngục tương ứng.

---

## 5. QUY TRÌNH 4 CỔNG KIỂM TOÁN BẮT BUỘC TRƯỚC KHI BUILD
Không bao giờ báo hoàn thành nếu bỏ qua bất kỳ bước nào sau đây:

1. **Render đối chiếu (`scripts/preview_renderer.py`):**
   - Xuất `_6views.png` (6 góc nhìn trực giao chuẩn) và `_hero34.png` (góc 3/4).
   - Tự soi bằng mắt đối chiếu với ảnh mẫu: kiểm tra tỷ lệ silhouette, độ nổi 3D đầu/mặt, khớp nối không hở khe, màu sắc không bệt tối. Nếu lệch -> sửa và render lại ngay.
2. **Kiểm toán hình học & tách Client/Server (`scripts/geo_validator.py`):**
   - Chạy `python scripts/geo_validator.py --check-server-split src/main/java` (kèm đường dẫn `.geo.json` của Boss).
   - Bắt buộc đạt **`RESULT: PASS (0 errors)`**.
3. **Đồng bộ tài nguyên:**
   - Cập nhật `vi_vn.json`, `en_us.json`, loot table, spawn egg/cấu trúc triệu hồi và đồng bộ `resourcepacks_out/` (nếu dự án có).
4. **Build xác thực:**
   - Chạy `.\gradlew.bat build --no-daemon` bắt buộc đạt **`BUILD SUCCESSFUL` với 0 lỗi**.
