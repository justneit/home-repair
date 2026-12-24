/** Common problems per category, matched by the category name (categories are admin-managed). */
const SUGGESTIONS: [RegExp, string[]][] = [
  [
    /gia dụng|tủ lạnh|máy giặt/u,
    [
      'Tủ lạnh không lạnh',
      'Máy giặt không vắt',
      'Bình nóng lạnh không nóng',
      'Bếp từ báo lỗi',
      'Thiết bị không lên nguồn',
    ],
  ],
  [
    /máy lạnh|điều hòa/u,
    [
      'Máy lạnh không mát',
      'Dàn lạnh chảy nước',
      'Vệ sinh máy lạnh',
      'Máy lạnh kêu to',
      'Lắp đặt máy lạnh',
    ],
  ],
  [
    /điện/u,
    [
      'Mất điện một phần nhà',
      'Ổ cắm không có điện',
      'Aptomat hay bị nhảy',
      'Lắp hoặc thay đèn',
      'Chập điện, có mùi khét',
    ],
  ],
  [
    /nước|thông tắc/u,
    [
      'Vòi nước bị rò rỉ',
      'Bồn cầu bị tắc',
      'Thoát nước chậm',
      'Nước yếu',
      'Rò rỉ ống nước âm tường',
    ],
  ],
  [
    /khóa/u,
    ['Mất chìa khóa, cần mở khóa', 'Khóa cửa bị kẹt', 'Thay ổ khóa mới', 'Lắp khóa điện tử'],
  ],
  [
    /sơn|chống thấm/u,
    ['Tường bị thấm, ẩm mốc', 'Sơn lại tường', 'Trần nhà bị nứt', 'Chống thấm sân thượng'],
  ],
  [
    /mộc|nội thất/u,
    ['Cửa tủ bị lệch', 'Ngăn kéo bị hỏng', 'Lắp ráp đồ nội thất', 'Cửa gỗ khó đóng'],
  ],
  [
    /khoan|lắp đặt/u,
    [
      'Lắp giá treo tivi',
      'Lắp kệ treo tường',
      'Lắp thanh treo rèm',
      'Treo gương hoặc tranh',
      'Lắp giàn phơi quần áo',
    ],
  ],
];

const GENERAL = ['Sửa chữa nhỏ trong nhà', 'Lắp đặt thiết bị', 'Cần kiểm tra và tư vấn'];

export function issueSuggestions(categoryName: string | undefined): string[] {
  if (!categoryName) return [];
  const name = categoryName.toLocaleLowerCase('vi');
  return SUGGESTIONS.find(([pattern]) => pattern.test(name))?.[1] ?? GENERAL;
}

/**
 * Title proposed from what the customer already entered: the chosen issue, otherwise the first
 * sentence of the description, otherwise the category.
 */
export function suggestTitle(issue: string | null, description: string, categoryName?: string) {
  if (issue) return issue;
  const sentence = description
    .trim()
    .split(/[.!?\n]/u, 1)[0]
    .replace(/\s+/gu, ' ')
    .trim();
  if (sentence.length >= 5) {
    if (sentence.length <= 80) return capitalize(sentence);
    const cut = sentence.slice(0, 80);
    return `${capitalize(cut.slice(0, Math.max(cut.lastIndexOf(' '), 40)))}…`;
  }
  return categoryName ? `Cần hỗ trợ: ${categoryName}` : '';
}

function capitalize(value: string) {
  return value.charAt(0).toLocaleUpperCase('vi') + value.slice(1);
}
