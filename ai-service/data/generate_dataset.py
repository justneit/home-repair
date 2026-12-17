"""Generate a realistic, diverse Vietnamese home-repair dataset aligned with Homivo's 8 categories."""

from __future__ import annotations

import csv
import random
from dataclasses import dataclass
from pathlib import Path

CATEGORIES: list[str] = [
    "Điện dân dụng",
    "Sửa chữa đường nước",
    "Sửa chữa máy lạnh",
    "Sửa chữa điện gia dụng",
    "Sửa khóa",
    "Sơn và sửa chữa nhà",
    "Mộc và nội thất",
    "Dịch vụ sửa chữa khác",
]


@dataclass(frozen=True)
class Scenario:
    category: str
    code: str
    symptoms: tuple[str, ...]
    contexts: tuple[str, ...]
    urgency: str  # LOW | MEDIUM | HIGH
    price_min: int
    price_max: int


SCENARIOS: list[Scenario] = [
    # 1. Điện dân dụng
    Scenario(
        "Điện dân dụng",
        "elec_spark_outlet",
        (
            "ổ cắm điện cắm bếp từ vào bị đánh tia lửa và có mùi khét",
            "ổ điện âm tường bị cháy sém đen, cắm phích vào nổ lách tách",
            "công tắc đèn bị nóng ran và bốc mùi nhựa cháy khét",
            "ổ cắm chỗ bàn làm việc lỏng chân cắm, xẹt lửa mỗi lần cắm sạc",
        ),
        ("ở phòng bếp", "trong phòng ngủ", "ngay phòng khách", "ở tầng trệt"),
        "HIGH",
        200_000,
        450_000,
    ),
    Scenario(
        "Điện dân dụng",
        "elec_cb_trip",
        (
            "aptomat tổng cứ bật lên vài phút là tự nhảy ngắt điện cả nhà",
            "cb nhánh tầng 2 bị nhảy liên tục khi bật nhiều thiết bị điện",
            "cầu dao điện tự động sập xuống mỗi khi trời mưa ẩm",
            "mất điện riêng một phòng trong khi các phòng khác vẫn có điện bình thường",
        ),
        ("từ tối hôm qua", "sáng nay vừa bị", "cứ tầm chiều tối là bị", "chưa rõ chạm dây chỗ nào"),
        "HIGH",
        250_000,
        600_000,
    ),
    Scenario(
        "Điện dân dụng",
        "elec_lighting",
        (
            "đèn led âm trần phòng khách chập chờn nhấp nháy liên tục rồi tắt hẳn",
            "cần thay mới 4 bóng đèn downlight thạch cao và kiểm tra chấn lưu",
            "đèn tuýp hành lang bật công tắc không sáng dù đã thử bóng mới",
            "lắp thêm bộ đèn ốp trần ban công và đi dây công tắc riêng",
        ),
        ("ở căn hộ chung cư", "tại nhà phố tầng 1", "trần cao khoảng 3m", "đã mua sẵn bóng đèn"),
        "LOW",
        150_000,
        350_000,
    ),
    Scenario(
        "Điện dân dụng",
        "elec_wiring_install",
        (
            "muốn kéo thêm đường dây điện nổi có nẹp nhựa và lắp 2 ổ cắm đôi mới",
            "đi lại dây nguồn chịu tải riêng cho bếp điện và lắp thêm cb chống giật",
            "dây điện trên trần la phông bị chuột cắn đứt làm mất nguồn ổ cắm",
            "thay loạt mặt công tắc ổ cắm cũ bị ố vàng và lỏng lẻo trong phòng",
        ),
        ("khoảng cách dây tầm 8 mét", "ở phòng trọ tầng 3", "cần thợ có thang chữ A", "làm trong cuối tuần"),
        "MEDIUM",
        300_000,
        750_000,
    ),
    Scenario(
        "Điện dân dụng",
        "elec_ceiling_fan",
        (
            "quạt trần quay rất chậm, kêu lạch cạch và hộp số điều chỉnh không ăn",
            "cần lắp mới quạt trần 5 cánh có điều khiển từ xa lên móc chờ sẵn",
            "quạt treo tường bật lên chỉ ù ù không quay cánh, sờ bầu quạt thấy nóng",
        ),
        ("ở phòng khách", "trong phòng ăn", "trần bê tông có móc sẵn", "cần cân chỉnh chống rung"),
        "MEDIUM",
        200_000,
        500_000,
    ),
    # 2. Sửa chữa đường nước
    Scenario(
        "Sửa chữa đường nước",
        "plumb_burst_pipe",
        (
            "ống cấp nước pvc dưới gầm bếp bị nứt vỡ xì nước mạnh tràn ngập sàn",
            "gãy chân ren vòi nước âm tường làm nước phun xối xả phải khóa van tổng",
            "dây cấp nước bồn cầu bị bục đầu tán, nước chảy lênh láng khắp nhà tắm",
            "ống nước nóng ppr trên hộp kỹ thuật bị rò nước chảy thành dòng xuống trần",
        ),
        ("đang phải khóa nước cả nhà", "cần thợ qua gấp ngay", "nước chảy ướt hết tủ dưới", "ở tầng 2"),
        "HIGH",
        250_000,
        650_000,
    ),
    Scenario(
        "Sửa chữa đường nước",
        "plumb_clogged_drain",
        (
            "bồn rửa chén bị nghẹt cứng, nước ứ đọng rút cực chậm và bốc mùi hôi",
            "cống thoát sàn nhà tắm bị tắc tóc và cặn xà phòng, tắm xong nước ngập mắt cá",
            "bồn cầu xả nước không trôi, nước dâng gần đầy bệ rồi rút rất từ từ",
            "đường ống thoát nước chậu lavabo bị tắc nghẽn dầu mỡ đã đổ bột thông mà ko hết",
        ),
        ("bị từ hôm qua", "ở nhà vệ sinh phụ", "trong bếp chung cư", "cần máy lò xo thông tắc"),
        "MEDIUM",
        250_000,
        600_000,
    ),
    Scenario(
        "Sửa chữa đường nước",
        "plumb_faucet_leak",
        (
            "vòi nước bồn rửa bát khóa chặt rồi vẫn nhỏ giọt tí tách suốt đêm",
            "bộ xả phao bồn cầu không ngắt nước làm nước rỉ liên tục vào lòng bồn",
            "củ sen tắm nóng lạnh bị rỉ nước ở khớp nối và tay gạt rất cứng",
            "vòi xịt vệ sinh bị xì nước ở đầu bấm, muốn thay luôn dây và đầu xịt mới",
        ),
        ("ở phòng tắm chính", "đã thử siết lại nhưng không được", "chưa mua phụ kiện thay", "làm giờ hành chính"),
        "LOW",
        150_000,
        380_000,
    ),
    Scenario(
        "Sửa chữa đường nước",
        "plumb_water_pump",
        (
            "máy bơm nước đẩy lên bồn sân thượng chạy kêu to nhưng nước không lên",
            "phao điện tự động bồn nước bị hỏng khiến máy bơm tràn bồn không tự ngắt",
            "máy bơm tăng áp cứ đóng ngắt tạch tạch liên tục dù không ai mở vòi nước",
        ),
        ("bồn inox trên sân thượng tầng 4", "nhà đang hết nước sinh hoạt", "cần kiểm tra rơ le và tụ bơm", "từ sáng nay"),
        "HIGH",
        300_000,
        800_000,
    ),
    Scenario(
        "Sửa chữa đường nước",
        "plumb_fixture_install",
        (
            "cần thợ tháo chậu lavabo cũ bị nứt và lắp bộ chậu vòi rửa mặt mới",
            "lắp đường ống cấp thoát nước cho vị trí đặt máy rửa chén mới mua",
            "thay bộ xi phông ống ruột gà dưới chậu rửa bát bị mục rách chảy nước",
        ),
        ("đã có sẵn vật tư chính", "dưới tủ bếp gỗ", "ở chung cư tầng 10", "hẹn chiều mai"),
        "LOW",
        200_000,
        550_000,
    ),
    # 3. Sửa chữa máy lạnh
    Scenario(
        "Sửa chữa máy lạnh",
        "ac_cleaning",
        (
            "cần vệ sinh bảo dưỡng định kỳ 2 bộ máy lạnh treo tường lâu ngày bám bụi",
            "điều hòa phòng ngủ có mùi ẩm mốc khó chịu khi mới bật, muốn xịt rửa dàn lạnh",
            "vệ sinh máy lạnh inverter 1.5hp và kiểm tra áp suất gas bổ sung nếu thiếu",
        ),
        ("lâu rồi khoảng 8 tháng chưa rửa", "ở tầng 2 và tầng 3", "dàn nóng đặt ngoài ban công dễ đứng", "làm cuối tuần"),
        "LOW",
        180_000,
        400_000,
    ),
    Scenario(
        "Sửa chữa máy lạnh",
        "ac_water_drip",
        (
            "cục lạnh điều hòa bị chảy nước nhỏ thành dòng xuống tường và sàn gỗ",
            "máy lạnh chạy tầm 30 phút là rỉ nước từ máng thoát ngưng tụ ướt đẫm đệm",
            "ống thoát nước ngưng máy lạnh bị nghẹt rêu làm nước tràn ngược ra mặt trước",
        ),
        ("ngay trên đầu giường ngủ", "sợ ướt hỏng sàn gỗ", "bị từ đêm qua", "máy Daikin 1 ngựa"),
        "MEDIUM",
        180_000,
        380_000,
    ),
    Scenario(
        "Sửa chữa máy lạnh",
        "ac_not_cooling",
        (
            "máy lạnh vẫn chạy quạt gió nhưng hoàn toàn không mát dù để 18 độ",
            "điều hòa đóng tuyết trắng xóa trên dàn lạnh và hơi lạnh thổi ra rất yếu",
            "cục nóng ngoài ban công không chạy quạt không đóng block, trong nhà chỉ có gió nóng",
            "máy lạnh nháy đèn báo lỗi liên tục rồi tự tắt sau 5 phút khởi động",
        ),
        ("trời đang rất nóng nhà có trẻ nhỏ", "máy Panasonic inverter", "dùng được 4 năm", "cần kiểm tra gas hoặc tụ"),
        "MEDIUM",
        350_000,
        950_000,
    ),
    Scenario(
        "Sửa chữa máy lạnh",
        "ac_board_or_relocate",
        (
            "tháo dỡ di dời bộ máy lạnh từ phòng cũ sang lắp ở phòng mới cùng tầng",
            "máy lạnh bị chập bo mạch dàn nóng có mùi khét và nhảy cb riêng của máy",
            "lắp đặt máy lạnh mới mua lên ống đồng âm tường có sẵn và hút chân không nạp gas",
        ),
        ("ống đồng dài khoảng 4m", "cần giá đỡ dàn nóng mới", "chung cư có lô gia", "cần thợ chuyên điện lạnh"),
        "HIGH",
        500_000,
        1_300_000,
    ),
    # 4. Sửa chữa điện gia dụng
    Scenario(
        "Sửa chữa điện gia dụng",
        "app_fridge",
        (
            "tủ lạnh ngăn đá vẫn đông nhẹ nhưng ngăn mát hoàn toàn không lạnh làm hỏng đồ ăn",
            "tủ lạnh inverter kêu rè rè to bất thường ở phía sau và hai bên hông nóng rực",
            "tủ lạnh bị đóng tuyết dày cứng ở dàn lạnh, quạt gió ngăn đông không chạy",
            "ron cao su cửa tủ lạnh bị chai hở khiến hơi lạnh thoát ra ngoài và đọng sương",
        ),
        ("tủ lạnh 2 cánh 350 lít", "đang chứa nhiều thực phẩm", "bị từ hôm kia", "tại phòng bếp"),
        "MEDIUM",
        300_000,
        850_000,
    ),
    Scenario(
        "Sửa chữa điện gia dụng",
        "app_washing_machine",
        (
            "máy giặt cửa ngang giặt xong không xả được nước và báo lỗi E20 trên màn hình",
            "lồng máy giặt khi vắt rung lắc dữ dội đập thình thịch và dịch chuyển khỏi chân đế",
            "máy giặt bấm nút khởi động chỉ nghe tiếng tạch nhưng không cấp nước vào lồng",
            "cửa máy giặt lồng ngang bị kẹt công tắc khóa cửa không mở lấy quần áo ra được",
        ),
        ("máy Electrolux 9kg", "đặt ở sân phơi tầng thượng", "quần áo vẫn đang kẹt bên trong", "cần sửa sớm"),
        "MEDIUM",
        280_000,
        780_000,
    ),
    Scenario(
        "Sửa chữa điện gia dụng",
        "app_water_heater",
        (
            "bình nóng lạnh nhà tắm bật đèn đỏ sáng nhưng chờ 30 phút nước vẫn lạnh ngắt",
            "máy nước nóng trực tiếp bị nhảy nút chống giật ELCB liên tục và chạm vỏ thấy tê nhẹ",
            "bình nước nóng gián tiếp bị rỉ nước vàng ở đáy bình và thanh magie lâu chưa thay",
        ),
        ("trong nhà tắm tầng 2", "nghi rò điện thanh đốt rất nguy hiểm", "đã ngắt cb bình nóng lạnh", "máy Ariston 30L"),
        "HIGH",
        250_000,
        700_000,
    ),
    Scenario(
        "Sửa chữa điện gia dụng",
        "app_microwave_stove",
        (
            "lò vi sóng vẫn sáng đèn và quay đĩa nhưng thức ăn bên trong không nóng chút nào",
            "bếp từ đôi bật lên báo lỗi E0 không nhận nồi và quạt tản nhiệt dưới đáy không quay",
            "máy lọc nước ro chạy bơm liên tục không ngắt và vòi lấy nước ra rất yếu",
        ),
        ("ở gian bếp gia đình", "dùng được hơn 3 năm", "chưa từng sửa lần nào", "nhờ thợ mang linh kiện kiểm tra"),
        "LOW",
        220_000,
        650_000,
    ),
    # 5. Sửa khóa
    Scenario(
        "Sửa khóa",
        "lock_locked_out",
        (
            "bỏ quên chìa khóa trong nhà và cửa sập chốt tự động giờ đứng ngoài không vào được",
            "ổ khóa phòng ngủ bị kẹt chốt cứng ngắc, có người nhà bị kẹt bên trong không mở được",
            "gãy nửa chìa khóa nằm kẹt sâu trong ruột ổ khóa cửa chính lúc mở cửa về nhà",
            "mất chùm chìa khóa cửa cổng sắt và cửa gỗ chính, cần thợ mở khóa khẩn cấp",
        ),
        ("đang đứng chờ trước cửa nhà", "cần thợ tới ngay trong 30 phút", "khóa tay gạt cửa gỗ", "buổi tối"),
        "HIGH",
        180_000,
        450_000,
    ),
    Scenario(
        "Sửa khóa",
        "lock_replace_cylinder",
        (
            "mới thuê lại căn hộ nên muốn thay mới ruột ổ khóa cửa chính cho an toàn",
            "tay nắm tròn ổ khóa cửa nhà vệ sinh bị tuôn răng xoay tròn không rút lưỡi gà được",
            "ổ khóa cửa sắt kéo bị rỉ sét nặng, tra dầu vẫn rất rít phải lắc mạnh mới mở được",
        ),
        ("cửa gỗ dày 4cm", "nhờ thợ mang theo vài mẫu ruột khóa tốt", "làm trong chiều nay", "ở tầng 1"),
        "MEDIUM",
        200_000,
        550_000,
    ),
    Scenario(
        "Sửa khóa",
        "lock_smart_door",
        (
            "khóa điện tử vân tay hết pin và cổng sạc dự phòng tiếp xúc kém không nhận mã số",
            "cần lắp mới bộ khóa thông minh vân tay thẻ từ thay cho khóa cơ cửa căn hộ",
            "khóa từ cửa kính văn phòng chốt tự động không ăn khớp do cánh cửa hơi xệ",
        ),
        ("cửa gỗ chống cháy chung cư", "đã mua sẵn bộ khóa vân tay", "cần khoét đố cửa chuẩn", "hẹn sáng thứ bảy"),
        "MEDIUM",
        350_000,
        950_000,
    ),
    # 6. Sơn và sửa chữa nhà
    Scenario(
        "Sơn và sửa chữa nhà",
        "paint_room_refresh",
        (
            "tường phòng ngủ bị ố bẩn và bong lớp sơn cũ, muốn cạo bả dặm vá rồi sơn lại 2 lớp",
            "cần sơn mới lại toàn bộ phòng khách khoảng 25m2 sàn màu trắng kem sau khi trả mặt bằng",
            "dặm vá các lỗ đinh treo tranh và sơn phủ lại bức tường mặt tiền phòng ăn",
        ),
        ("diện tích tường khoảng 40m2", "nhờ thợ tư vấn mã sơn lau chùi được", "cần che bạt đồ đạc kỹ", "làm trong 1-2 ngày"),
        "LOW",
        700_000,
        2_200_000,
    ),
    Scenario(
        "Sơn và sửa chữa nhà",
        "paint_waterproof_wall",
        (
            "tường mặt ngoài tiếp giáp mưa bị thấm ẩm loang lổ mốc đen và phồng rộp sơn bên trong",
            "trần nhà vệ sinh tầng dưới bị ố vàng thấm nước từ sàn tầng trên nhỏ giọt xuống",
            "chân tường tầng trệt bị ẩm ngược bong tróc vữa, cần xử lý chống thấm và trát sơn lại",
            "khe tiếp giáp ban công và tường bị nứt chân chim làm nước mưa ngấm vào góc phòng",
        ),
        ("mùa mưa thấm càng nặng", "rộng khoảng 6-8m2", "cần khảo sát kỹ nguyên nhân thấm", "ở nhà phố 3 tầng"),
        "MEDIUM",
        900_000,
        2_800_000,
    ),
    Scenario(
        "Sơn và sửa chữa nhà",
        "paint_tile_ceiling",
        (
            "vài viên gạch lát nền phòng khách bị phồng rộp bung keo và nứt vỡ khi đi lên",
            "trần thạch cao bị ẩm mục võng xuống một mảng lớn có nguy cơ rơi vữa nguy hiểm",
            "cần chà lại đường ron gạch sàn nhà tắm bị đen bong tróc để chống thấm xuống dưới",
        ),
        ("khoảng 6 viên gạch 60x60", "còn gạch dự phòng cùng màu", "cần cắt dỡ gọn ít bụi", "trong tuần này"),
        "HIGH",
        450_000,
        1_400_000,
    ),
    # 7. Mộc và nội thất
    Scenario(
        "Mộc và nội thất",
        "wood_cabinet_hinge",
        (
            "cánh tủ bếp gỗ công nghiệp bị bung vít bản lề giảm chấn xệ hẳn xuống không đóng khít",
            "ray trượt ngăn kéo tủ quần áo bị kẹt bi lệch đường ray kéo ra vào rất nặng",
            "cửa lùa tủ áo bị trật bánh xe khỏi ray dưới không đẩy ngang qua lại được",
        ),
        ("gỗ mdf hơi bị bở lỗ vít cũ", "tủ bếp dưới chậu rửa", "khoảng 3-4 bản lề cần thay", "ở chung cư"),
        "LOW",
        180_000,
        450_000,
    ),
    Scenario(
        "Mộc và nội thất",
        "wood_door_sag",
        (
            "cửa gỗ phòng ngủ bị xệ bản lề cạ sát xuống nền gạch mỗi lần đóng mở kêu kẹt lớn",
            "khung bao cửa gỗ nhà tắm bị ẩm trương nở làm cánh cửa kẹt cứng không khép chốt được",
            "cần bào chỉnh cạnh cửa gỗ tự nhiên bị cong vênh và thay bộ bản lề lá inox mới",
        ),
        ("cửa gỗ tự nhiên khá nặng", "cần máy bào tay chỉnh tại chỗ", "bị sau đợt nồm ẩm", "làm buổi sáng"),
        "MEDIUM",
        220_000,
        550_000,
    ),
    Scenario(
        "Mộc và nội thất",
        "wood_furniture_assembly",
        (
            "mới mua bộ giường gỗ 1m8 và tủ đầu giường đóng hộp sẵn cần thợ lắp ráp hoàn chỉnh",
            "giường ngủ gỗ bị gãy 2 thanh thang đỡ giát giường kêu cót két mạnh khi nằm",
            "cần tháo rời tủ quần áo gỗ 4 cánh chuyển sang phòng bên cạnh rồi lắp lại chắc chắn",
            "bàn làm việc và kệ sách gỗ lắp ghép cần bắt vít gia cố chống rung lắc",
        ),
        ("đã có đủ ốc vít phụ kiện đi kèm", "ở phòng ngủ tầng 2", "cần máy khoan bắt vít", "hẹn chiều thứ bảy"),
        "LOW",
        250_000,
        650_000,
    ),
    # 8. Dịch vụ sửa chữa khác
    Scenario(
        "Dịch vụ sửa chữa khác",
        "other_curtain_rack",
        (
            "cần khoan tường bê tông lắp giàn phơi thông minh gắn trần ngoài ban công chung cư",
            "thanh treo rèm cửa sổ bị tuột tắc kê rơi một đầu xuống, cần khoan bắt lại chắc chắn",
            "nhờ thợ khoan gạch men nhà tắm lắp kệ góc inox, thanh treo khăn và gương soi",
            "treo giá đỡ tivi 55 inch lên tường gạch và lắp kệ gỗ trang trí bên dưới",
        ),
        ("tường bê tông cứng cần khoan bê tông", "đã mua sẵn phụ kiện", "ở căn hộ tầng 15", "làm ngoài giờ chiều"),
        "LOW",
        150_000,
        400_000,
    ),
    Scenario(
        "Dịch vụ sửa chữa khác",
        "other_iron_gate_roof",
        (
            "bản lề cửa cổng sắt ngoài sân bị đứt mối hàn làm cánh cổng nghiêng xệ nguy hiểm",
            "mái tôn sân sau bị bung đinh vít tốc mép tôn dột nước khi mưa to gió lớn",
            "lưới chống muỗi cửa sổ ban công bị rách khung nhôm cần thay lưới inox mới",
            "cửa nhôm kính phòng tắm bị xệ bản lề sàn thủy lực đóng quá nhanh đập mạnh",
        ),
        ("cần máy hàn sắt cầm tay", "mái cao khoảng 3.5m", "ở nhà riêng trong hẻm rộng", "cần xử lý sớm trước mưa"),
        "MEDIUM",
        300_000,
        850_000,
    ),
    Scenario(
        "Dịch vụ sửa chữa khác",
        "other_general_handyman",
        (
            "cần thợ đa năng kiểm tra sửa mấy việc lặt vặt: bắt lại tay vịn cầu thang inox và bơm keo silicon vách kính",
            "vách kính cường lực nhà tắm bị hở keo chân đế làm nước tràn ra khu khô bên ngoài",
            "cửa cuốn gara bấm remote kêu tít nhưng motor trượt xích không kéo nan cửa lên được",
        ),
        ("có xe đang để trong gara cần mở đi làm", "nhà phố mặt tiền", "làm gọn trong buổi sáng", "nhờ báo giá trước"),
        "MEDIUM",
        250_000,
        750_000,
    ),
]

OPENERS: list[str] = [
    "",
    "Nhà mình đang gặp tình trạng ",
    "Nhờ thợ qua kiểm tra giúp, ",
    "Mình cần tìm thợ xử lý: ",
    "Hiện tại ở nhà ",
    "Cho mình đặt lịch sửa, ",
    "Hôm nay phát hiện ",
]

CLOSERS: list[str] = [
    "",
    " Nhờ thợ báo giá chi phí công và vật tư giúp mình.",
    " Mình đã chụp hình hiện trạng, cần người có kinh nghiệm xử lý gọn.",
    " Mong có thợ nhận sớm trong ngày.",
    " Báo giá rõ trước khi làm nhé.",
    " Mình ở nhà cả ngày nên ghé lúc nào cũng tiện.",
]

SCALE_MODIFIERS: list[tuple[str, float, str | None]] = [
    ("", 1.0, None),
    (", số lượng 2 chỗ cần làm cùng lúc", 1.35, None),
    (", hư khá nặng chắc phải thay linh kiện mới", 1.25, None),
    (", lỗi nhỏ thôi cần kiểm tra nhanh", 0.85, None),
    (", đang rất gấp vì ảnh hưởng sinh hoạt cả nhà", 1.15, "HIGH"),
]

COLLOQUIAL_SWAPS: list[tuple[str, str]] = [
    ("không", "ko"),
    ("được", "đc"),
    ("nhà vệ sinh", "wc"),
    ("máy lạnh", "điều hòa"),
    ("bồn rửa chén", "chậu rửa bát"),
    ("bình nóng lạnh", "máy nước nóng"),
    ("aptomat", "cb"),
    ("phòng khách", "p.khách"),
    ("kiểm tra", "ktra"),
]

NO_ACCENT_MAP = str.maketrans(
    "àáảãạăắằẳẵặâấầẩẫậèéẻẽẹêếềểễệìíỉĩịòóỏõọôốồổỗộơớờởỡợùúủũụưứừửữựỳýỷỹỵđ",
    "aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd",
)

# Realistic borderline examples where two domains overlap slightly in everyday speech
BORDERLINE_SAMPLES: list[tuple[str, str, str, int, int]] = [
    (
        "Bình nóng lạnh trong wc bật không lên đèn báo, chưa rõ đứt dây nguồn ngoài hay hỏng rơ le trong bình",
        "Sửa chữa điện gia dụng",
        "MEDIUM",
        220_000,
        550_000,
    ),
    (
        "Ổ cắm cấp nguồn cho máy giặt ngoài ban công bị lỏng cháy chân cắm làm máy không vào điện",
        "Điện dân dụng",
        "HIGH",
        180_000,
        400_000,
    ),
    (
        "Ống nước âm tường rò lâu ngày làm mảng tường phòng bên cạnh bị ẩm mốc tróc sơn, cần sửa ống trước",
        "Sửa chữa đường nước",
        "MEDIUM",
        350_000,
        850_000,
    ),
    (
        "Tường phòng ngủ đã sửa xong ống nước giờ cần cạo lớp sơn phồng rộp bả lại và sơn chống thấm",
        "Sơn và sửa chữa nhà",
        "LOW",
        650_000,
        1_600_000,
    ),
    (
        "Cửa gỗ phòng khách bị xệ cạ nền nên chốt khóa tay gạt lệch lỗ không gài khóa được, cần chỉnh bản lề cửa gỗ",
        "Mộc và nội thất",
        "MEDIUM",
        220_000,
        500_000,
    ),
    (
        "Ổ khóa cửa gỗ vẫn đóng khít nhưng ruột khóa bị kẹt bi cắm chìa không vặn được cần thay củ khóa",
        "Sửa khóa",
        "MEDIUM",
        200_000,
        480_000,
    ),
    (
        "Máy lạnh chạy êm nhưng ống thoát nước ngưng tuột khớp nối nhỏ nước xuống ban công",
        "Sửa chữa máy lạnh",
        "LOW",
        150_000,
        320_000,
    ),
    (
        "Cần khoan tường gạch lắp giá treo tivi và nẹp gọn dây cáp tín hiệu ngoài phòng khách",
        "Dịch vụ sửa chữa khác",
        "LOW",
        180_000,
        380_000,
    ),
]


def round_vnd(amount: float) -> int:
    return max(100_000, int(round(amount / 10_000.0) * 10_000))


def build_rows(seed: int = 42, target_per_scenario: int = 85) -> list[dict[str, object]]:
    rng = random.Random(seed)
    seen_texts: set[str] = set()
    rows: list[dict[str, object]] = []

    for scenario in SCENARIOS:
        count = 0
        attempts = 0
        while count < target_per_scenario and attempts < target_per_scenario * 15:
            attempts += 1
            symptom = rng.choice(scenario.symptoms)
            context = rng.choice(scenario.contexts)
            opener = rng.choice(OPENERS)
            closer = rng.choice(CLOSERS)
            scale_text, price_mult, urgency_override = rng.choice(SCALE_MODIFIERS)

            text = symptom
            if rng.random() < 0.42:
                src, dst = rng.choice(COLLOQUIAL_SWAPS)
                if src in text:
                    text = text.replace(src, dst, 1)

            if rng.random() < 0.8:
                text = f"{text} {context}"

            text = f"{opener}{text}{scale_text}.{closer}".strip()
            text = " ".join(text.split())
            # 18% of users type Vietnamese without diacritics or partial typos on mobile
            if rng.random() < 0.18:
                words = text.split(" ")
                text = " ".join(
                    w.translate(NO_ACCENT_MAP) if rng.random() < 0.75 else w for w in words
                )
            if text in seen_texts:
                continue
            seen_texts.add(text)

            urgency = urgency_override or scenario.urgency
            # Occasional realistic urgency variation
            if urgency == "MEDIUM" and rng.random() < 0.08:
                urgency = rng.choice(["LOW", "HIGH"])

            jitter_min = rng.uniform(0.90, 1.12)
            jitter_max = rng.uniform(0.92, 1.15)
            p_min = round_vnd(scenario.price_min * price_mult * jitter_min)
            p_max = round_vnd(max(p_min + 80_000, scenario.price_max * price_mult * jitter_max))

            rows.append(
                {
                    "description": text,
                    "category": scenario.category,
                    "urgency": urgency,
                    "price_min": p_min,
                    "price_max": p_max,
                    "scenario_code": scenario.code,
                }
            )
            count += 1

    # Add borderline samples with minor phrasing variations across splits
    for idx, (base_text, cat, urg, p_min, p_max) in enumerate(BORDERLINE_SAMPLES):
        for opener in OPENERS[:5]:
            for closer in CLOSERS[:3]:
                text = f"{opener}{base_text}.{closer}".strip()
                text = " ".join(text.split())
                if text in seen_texts:
                    continue
                seen_texts.add(text)
                rows.append(
                    {
                        "description": text,
                        "category": cat,
                        "urgency": urg,
                        "price_min": round_vnd(p_min * rng.uniform(0.92, 1.08)),
                        "price_max": round_vnd(p_max * rng.uniform(0.92, 1.10)),
                        "scenario_code": f"borderline_{idx}",
                    }
                )

    # Add realistic ambiguous / cross-domain everyday queries (where 2 categories genuinely overlap)
    ambiguous_pairs: list[tuple[str, str, str, str, int, int]] = [
        (
            "Nước trên trần thạch cao nhỏ giọt ngay chỗ đèn led âm trần làm đèn chớp tắt",
            "Sửa chữa đường nước",
            "Điện dân dụng",
            "HIGH",
            300_000,
            750_000,
        ),
        (
            "Cửa gỗ phòng tắm bị xệ sát gạch làm chốt khóa tay gạt kẹt cứng không vặn khóa được",
            "Mộc và nội thất",
            "Sửa khóa",
            "MEDIUM",
            200_000,
            500_000,
        ),
        (
            "Máy nước nóng trong nhà tắm bật cb lên là nhảy át tổng không rõ chạm dây tường hay hỏng máy",
            "Sửa chữa điện gia dụng",
            "Điện dân dụng",
            "HIGH",
            250_000,
            650_000,
        ),
        (
            "Tường hộp kỹ thuật ẩm ướt bong mảng sơn lớn nghi rỉ ống nước bên trong",
            "Sơn và sửa chữa nhà",
            "Sửa chữa đường nước",
            "MEDIUM",
            500_000,
            1_400_000,
        ),
        (
            "Cục nóng điều hòa ngoài ban công kêu ù to và làm nhảy ổ điện cấp nguồn",
            "Sửa chữa máy lạnh",
            "Điện dân dụng",
            "HIGH",
            350_000,
            900_000,
        ),
        (
            "Cửa nhôm kính lùa bị kẹt bánh xe dưới ray và móc khóa gạt không ăn khớp",
            "Dịch vụ sửa chữa khác",
            "Sửa khóa",
            "LOW",
            200_000,
            480_000,
        ),
        (
            "Tủ gỗ dưới bồn rửa chén bị ngấm nước rò từ xi phông làm bung bản lề cánh tủ",
            "Mộc và nội thất",
            "Sửa chữa đường nước",
            "MEDIUM",
            220_000,
            550_000,
        ),
        (
            "Cần thợ ghé nhà kiểm tra xử lý mấy chỗ hư lặt vặt trong phòng trọ trước khi trả nhà",
            "Dịch vụ sửa chữa khác",
            "Sơn và sửa chữa nhà",
            "LOW",
            250_000,
            700_000,
        ),
    ]
    for idx, (base_text, primary_cat, alt_cat, urg, p_min, p_max) in enumerate(ambiguous_pairs):
        for v_idx in range(28):
            opener = OPENERS[v_idx % len(OPENERS)]
            closer = CLOSERS[v_idx % len(CLOSERS)]
            variant_suffix = f" (ưu tiên kiểm tra {v_idx % 4 + 1} vị trí)" if v_idx >= 14 else ""
            text = f"{opener}{base_text}{variant_suffix}.{closer}".strip()
            if v_idx % 3 == 0:
                text = text.translate(NO_ACCENT_MAP)
            text = " ".join(text.split())
            if text in seen_texts:
                continue
            seen_texts.add(text)
            chosen_cat = primary_cat if rng.random() < 0.68 else alt_cat
            rows.append(
                {
                    "description": text,
                    "category": chosen_cat,
                    "urgency": urg,
                    "price_min": round_vnd(p_min * rng.uniform(0.90, 1.12)),
                    "price_max": round_vnd(p_max * rng.uniform(0.90, 1.12)),
                    "scenario_code": f"ambiguous_{idx}",
                }
            )

    rng.shuffle(rows)
    return rows


def generate_csv(output_path: Path | None = None) -> Path:
    target = output_path or (Path(__file__).resolve().parent / "issues_vn.csv")
    target.parent.mkdir(parents=True, exist_ok=True)
    rows = build_rows()
    with target.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(
            f,
            fieldnames=["description", "category", "urgency", "price_min", "price_max", "scenario_code"],
        )
        writer.writeheader()
        writer.writerows(rows)
    return target


if __name__ == "__main__":
    out = generate_csv()
    print(f"Generated dataset at {out}")
