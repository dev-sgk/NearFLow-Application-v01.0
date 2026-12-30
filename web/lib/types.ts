export type AppRole = "CUSTOMER" | "OWNER" | "STAFF" | "DELIVERY";

export interface BilingualText {
  en: string;
  ta: string;
}

export interface ShopDto {
  id: string;
  code: string;
  name: BilingualText;
  area: BilingualText;
  address: string;
  phone: string;
  inviteLink: string;
  subscriptionPlanName: string;
  trialDaysRemaining: number;
  isReadOnly?: boolean;
}

export interface CategoryDto {
  id: string;
  name: BilingualText;
  artType: string;
}

export interface ProductDto {
  id: string;
  categoryId: string;
  name: BilingualText;
  unit: BilingualText;
  priceInr: number;
  isAvailable: boolean;
  stockCount: number;
  reorderLevel: number;
  nearestExpiryDays?: number | null;
}

export interface InventoryBatchDto {
  id: string;
  productId: string;
  batchCode: string;
  quantity: number;
  expiryDateLabel: string;
  daysToExpiry: number;
}

export interface ConsumableItemDto {
  id: string;
  name: BilingualText;
  quantity: number;
  unitLabel: BilingualText;
  reorderLevel: number;
}

export interface CustomerDto {
  id: string;
  name: string;
  phone: string;
  area: BilingualText;
  address: string;
  outstandingBalanceInr: number;
  emptyCansHeld: number;
  emptyCansReturnedTotal?: number;
  depositPerCanInr: number;
  cansThisMonth: number;
  isPhoneVerified?: boolean;
  notificationsEnabled?: boolean;
  isInactive?: boolean;
}

export interface OrderItemDto {
  productId: string;
  productName: BilingualText;
  unitPriceInr: number;
  quantity: number;
}

export interface OrderDto {
  id: string;
  orderNumber: string;
  customerId: string;
  customerName: string;
  customerPhone: string;
  area: BilingualText;
  address: string;
  items: OrderItemDto[];
  totalInr: number;
  status: string;
  paymentMode: string;
  slotLabel: BilingualText;
  createdAtLabel: string;
  assignedToName?: string | null;
  emptyCansReturned?: number;
  cashCollectedInr?: number;
  rating?: number | null;
}

export interface RecurringPlanDto {
  id: string;
  customerId: string;
  productId: string;
  productName: BilingualText;
  quantity: number;
  dayLabel: BilingualText;
  slotLabel: BilingualText;
  scheduleLabel: BilingualText;
  nextDeliveryLabel: BilingualText;
  isPaused?: boolean;
  pausedUntilLabel?: string | null;
  skippedNext?: boolean;
}

export interface LedgerEntryDto {
  id: string;
  customerId: string;
  dateLabel: string;
  description: BilingualText;
  amountInr: number;
  type: string;
  paymentChannel?: string | null;
}

export interface ExpenseEntryDto {
  id: string;
  category: BilingualText;
  amountInr: number;
  dateLabel: string;
  note: string;
}

export interface OnboardingStepDto {
  id: string;
  title: BilingualText;
  isDone: boolean;
}

export interface ShopSnapshotDto {
  shop: ShopDto;
  activeCustomerId: string;
  isDemoDataEnabled: boolean;
  categories: CategoryDto[];
  products: ProductDto[];
  batches: InventoryBatchDto[];
  consumables: ConsumableItemDto[];
  customers: CustomerDto[];
  orders: OrderDto[];
  recurringPlans: RecurringPlanDto[];
  ledgerEntries: LedgerEntryDto[];
  expenses: ExpenseEntryDto[];
  onboardingSteps: OnboardingStepDto[];
  staffMembers: string[];
  ownerEmail: string;
  isOwnerSignedUp: boolean;
  deliveryAreas: string[];
}

export interface SendOtpResponse {
  status: string;
  ttlSeconds: number;
  devOtpPreview?: string | null;
}

export interface TokenPairResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  userId: string;
  role: AppRole;
  shopId: string;
}
