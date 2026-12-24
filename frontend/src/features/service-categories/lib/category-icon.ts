import {
  Armchair,
  Drill,
  Droplets,
  KeyRound,
  LayoutGrid,
  PaintRoller,
  Refrigerator,
  Snowflake,
  Zap,
  type LucideIcon,
} from 'lucide-react';

const categories = [
  {
    pattern: /gia dụng|tủ lạnh|máy giặt/u,
    icon: Refrigerator,
    photo: 'sua-dien-gia-dung',
    focus: 13,
  },
  { pattern: /máy lạnh|điều hòa/u, icon: Snowflake, photo: 'sua-may-lanh', focus: 0 },
  { pattern: /điện/u, icon: Zap, photo: 'dien-dan-dung', focus: 22 },
  { pattern: /nước|thông tắc/u, icon: Droplets, photo: 'sua-duong-nuoc', focus: 18 },
  { pattern: /khóa/u, icon: KeyRound, photo: 'sua-khoa', focus: 17 },
  { pattern: /sơn|chống thấm/u, icon: PaintRoller, photo: 'son-sua-nha', focus: 15 },
  { pattern: /mộc|nội thất/u, icon: Armchair, photo: 'moc-noi-that', focus: 9 },
  { pattern: /khoan|lắp đặt/u, icon: Drill, photo: 'dich-vu-lap-dat', focus: 2 },
  { pattern: /dịch vụ sửa chữa khác/u, icon: LayoutGrid, photo: 'dich-vu-lap-dat', focus: 2 },
];

function matchCategory(name: string) {
  const normalized = name.toLocaleLowerCase('vi');
  return categories.find(({ pattern }) => pattern.test(normalized));
}

export function categoryIcon(name: string): LucideIcon {
  return matchCategory(name)?.icon ?? LayoutGrid;
}

export function categoryPhoto(name: string) {
  const category = matchCategory(name);
  if (!category) return { src: '/images/homivo-detail.webp', focus: 50 };
  return { src: `/images/services/${category.photo}.png`, focus: category.focus };
}
