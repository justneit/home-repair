import { categoryPhoto } from './category-icon';

it.each([
  ['Điện dân dụng', 'dien-dan-dung'],
  ['Sửa chữa đường nước', 'sua-duong-nuoc'],
  ['Sửa chữa máy lạnh', 'sua-may-lanh'],
  ['Sửa chữa điện gia dụng', 'sua-dien-gia-dung'],
  ['Sửa khóa', 'sua-khoa'],
  ['Sơn và sửa chữa nhà', 'son-sua-nha'],
  ['Mộc và nội thất', 'moc-noi-that'],
  ['Dịch vụ lắp đặt', 'dich-vu-lap-dat'],
  ['Dịch vụ sửa chữa khác', 'dich-vu-lap-dat'],
])('uses the matching service photo for %s', (name, photo) => {
  expect(categoryPhoto(name).src).toBe(`/images/services/${photo}.png`);
});

it('keeps a fallback photo for unknown services', () => {
  expect(categoryPhoto('Dịch vụ mới').src).toBe('/images/homivo-detail.webp');
});
