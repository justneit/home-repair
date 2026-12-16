export interface ServiceCategory {
  id: number;
  name: string;
  description: string | null;
  active: boolean;
  displayOrder: number;
}

export interface ServiceCategoryPayload {
  name: string;
  description: string | null;
  displayOrder: number;
}
