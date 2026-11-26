# AI Prompts

Each prompt is recorded verbatim. Each one is sent in a new chat.

**Preparation:** the `// seeded ... defect` comments were removed from the source before it was pasted, so the tool was not told where the defects are. No other code was changed.

**Discarded attempts:** before the run recorded below, this whole file was submitted to ChatGPT. The replies described the document or filled in the fields below and contained no tests. They are not used.

## Prompt 1: code only

- Tool: ChatGPT
- Model: GPT-6 (free)
- Date: 2026-11-26
- Fresh chat, no repository access: yes (a separate ChatGPT Temporary Chat)

~~~~text
Write JUnit 5 tests for the coupon and shipping logic of PricingService in the Java code below. Use Java 17. Return one complete, compilable test class named PricingServiceAiTest in package edu.testing.quickcart.service.

```java
// File: service/PricingService.java
package edu.testing.quickcart.service;

import edu.testing.quickcart.model.*;
import java.math.*;
import java.time.LocalDate;
import java.util.*;

public class PricingService {
    private static final BigDecimal BULK_RATE = new BigDecimal("0.05");
    private static final BigDecimal GOLD_RATE = new BigDecimal("0.10");
    private static final BigDecimal SHIPPING = new BigDecimal("8.99");
    private static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("100.00");
    private static final BigDecimal COUPON_MINIMUM = new BigDecimal("50.00");

    public OrderQuote quote(List<CartItem> items, CustomerTier tier, Coupon coupon,
                            String province, LocalDate orderDate) {
        Objects.requireNonNull(items); Objects.requireNonNull(tier);
        Objects.requireNonNull(province); Objects.requireNonNull(orderDate);
        if (items.isEmpty()) throw new IllegalArgumentException("cart must not be empty");

        BigDecimal merchandise = BigDecimal.ZERO;
        for (CartItem item : items) {
            BigDecimal line = item.product().unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            if (item.quantity() > 10) {
                line = line.multiply(BigDecimal.ONE.subtract(BULK_RATE));
            }
            merchandise = merchandise.add(line);
        }

        if (tier == CustomerTier.GOLD) {
            merchandise = merchandise.multiply(BigDecimal.ONE.subtract(GOLD_RATE));
        }

        if (coupon != null && isActive(coupon, orderDate)
                && merchandise.compareTo(COUPON_MINIMUM) >= 0) {
            merchandise = merchandise.subtract(coupon.amountOff());
            if (merchandise.signum() < 0) merchandise = BigDecimal.ZERO;
        }

        BigDecimal shipping = merchandise.compareTo(FREE_SHIPPING_THRESHOLD) > 0
                ? BigDecimal.ZERO : SHIPPING;

        BigDecimal taxRate = taxRateFor(province);
        BigDecimal tax = merchandise.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        merchandise = merchandise.setScale(2, RoundingMode.HALF_UP);
        shipping = shipping.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = merchandise.add(shipping).add(tax).setScale(2, RoundingMode.HALF_UP);
        return new OrderQuote(merchandise, shipping, tax, total);
    }

    private boolean isActive(Coupon c, LocalDate d) {
        return d.isAfter(c.startDate()) && d.isBefore(c.endDate());
    }

    private BigDecimal taxRateFor(String province) {
        return switch (province.toUpperCase(Locale.ROOT)) {
            case "ON" -> new BigDecimal("0.13");
            case "BC" -> new BigDecimal("0.12");
            case "AB" -> new BigDecimal("0.05");
            default -> throw new IllegalArgumentException("unsupported province: " + province);
        };
    }
}

// File: model/CartItem.java
package edu.testing.quickcart.model;
import java.util.Objects;
public record CartItem(Product product, int quantity) {
    public CartItem {
        Objects.requireNonNull(product);
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
    }
}

// File: model/Product.java
package edu.testing.quickcart.model;
import java.math.BigDecimal;
import java.util.Objects;
public record Product(String id, String name, BigDecimal unitPrice) {
    public Product {
        Objects.requireNonNull(id); Objects.requireNonNull(name); Objects.requireNonNull(unitPrice);
        if (id.isBlank() || name.isBlank()) throw new IllegalArgumentException("id/name must be nonblank");
        if (unitPrice.signum() < 0) throw new IllegalArgumentException("price must be nonnegative");
    }
}

// File: model/Coupon.java
package edu.testing.quickcart.model;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
public record Coupon(String code, BigDecimal amountOff, LocalDate startDate, LocalDate endDate) {
    public Coupon {
        Objects.requireNonNull(code); Objects.requireNonNull(amountOff); Objects.requireNonNull(startDate); Objects.requireNonNull(endDate);
        if (code.isBlank()) throw new IllegalArgumentException("code must be nonblank");
        if (amountOff.signum() < 0) throw new IllegalArgumentException("amountOff must be nonnegative");
        if (endDate.isBefore(startDate)) throw new IllegalArgumentException("endDate before startDate");
    }
}

// File: model/CustomerTier.java
package edu.testing.quickcart.model;
public enum CustomerTier { STANDARD, GOLD }

// File: model/OrderQuote.java
package edu.testing.quickcart.model;
import java.math.BigDecimal;
public record OrderQuote(BigDecimal merchandise, BigDecimal shipping, BigDecimal tax, BigDecimal total) {}
```
~~~~

## Prompt 2: code and specification

- Tool: ChatGPT
- Model: GPT-6 (free)
- Date: 2026-11-26
- Fresh chat, no repository access: yes (a separate ChatGPT Temporary Chat)

~~~~text
Write JUnit 5 tests for the coupon and shipping logic of PricingService in the Java code below. Use Java 17. Return one complete, compilable test class named PricingServiceAiTest in package edu.testing.quickcart.service. The specification below is authoritative: derive every expected value from it, not from what the code currently does.

## Pricing
1. Each line subtotal is `unit price × quantity`.
2. A **5% bulk discount** applies to a line when its quantity is **10 or more**.
3. A **GOLD** customer receives an additional **10% discount** on merchandise after any bulk discounts.
4. An active coupon is applied after bulk and GOLD discounts if discounted merchandise is at least **$50.00**. Coupon validity includes **both start and end dates**.
5. Discounted merchandise cannot become negative.
6. Shipping is **$8.99**, but is free when discounted merchandise is **$100.00 or more**.
7. Tax is applied to **discounted merchandise plus shipping**. Rates: ON 13%, BC 12%, AB 5%.
8. Tax is rounded to two decimal places using HALF_UP. The final total is merchandise + shipping + tax.

## Input constraints
- Cart must contain at least one item.
- Item quantity must be positive.
- Product price must be nonnegative.
- Supported tax provinces are ON, BC, and AB.

```java
// File: service/PricingService.java
package edu.testing.quickcart.service;

import edu.testing.quickcart.model.*;
import java.math.*;
import java.time.LocalDate;
import java.util.*;

public class PricingService {
    private static final BigDecimal BULK_RATE = new BigDecimal("0.05");
    private static final BigDecimal GOLD_RATE = new BigDecimal("0.10");
    private static final BigDecimal SHIPPING = new BigDecimal("8.99");
    private static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("100.00");
    private static final BigDecimal COUPON_MINIMUM = new BigDecimal("50.00");

    public OrderQuote quote(List<CartItem> items, CustomerTier tier, Coupon coupon,
                            String province, LocalDate orderDate) {
        Objects.requireNonNull(items); Objects.requireNonNull(tier);
        Objects.requireNonNull(province); Objects.requireNonNull(orderDate);
        if (items.isEmpty()) throw new IllegalArgumentException("cart must not be empty");

        BigDecimal merchandise = BigDecimal.ZERO;
        for (CartItem item : items) {
            BigDecimal line = item.product().unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            if (item.quantity() > 10) {
                line = line.multiply(BigDecimal.ONE.subtract(BULK_RATE));
            }
            merchandise = merchandise.add(line);
        }

        if (tier == CustomerTier.GOLD) {
            merchandise = merchandise.multiply(BigDecimal.ONE.subtract(GOLD_RATE));
        }

        if (coupon != null && isActive(coupon, orderDate)
                && merchandise.compareTo(COUPON_MINIMUM) >= 0) {
            merchandise = merchandise.subtract(coupon.amountOff());
            if (merchandise.signum() < 0) merchandise = BigDecimal.ZERO;
        }

        BigDecimal shipping = merchandise.compareTo(FREE_SHIPPING_THRESHOLD) > 0
                ? BigDecimal.ZERO : SHIPPING;

        BigDecimal taxRate = taxRateFor(province);
        BigDecimal tax = merchandise.multiply(taxRate).setScale(2, RoundingMode.HALF_UP);
        merchandise = merchandise.setScale(2, RoundingMode.HALF_UP);
        shipping = shipping.setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = merchandise.add(shipping).add(tax).setScale(2, RoundingMode.HALF_UP);
        return new OrderQuote(merchandise, shipping, tax, total);
    }

    private boolean isActive(Coupon c, LocalDate d) {
        return d.isAfter(c.startDate()) && d.isBefore(c.endDate());
    }

    private BigDecimal taxRateFor(String province) {
        return switch (province.toUpperCase(Locale.ROOT)) {
            case "ON" -> new BigDecimal("0.13");
            case "BC" -> new BigDecimal("0.12");
            case "AB" -> new BigDecimal("0.05");
            default -> throw new IllegalArgumentException("unsupported province: " + province);
        };
    }
}

// File: model/CartItem.java
package edu.testing.quickcart.model;
import java.util.Objects;
public record CartItem(Product product, int quantity) {
    public CartItem {
        Objects.requireNonNull(product);
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
    }
}

// File: model/Product.java
package edu.testing.quickcart.model;
import java.math.BigDecimal;
import java.util.Objects;
public record Product(String id, String name, BigDecimal unitPrice) {
    public Product {
        Objects.requireNonNull(id); Objects.requireNonNull(name); Objects.requireNonNull(unitPrice);
        if (id.isBlank() || name.isBlank()) throw new IllegalArgumentException("id/name must be nonblank");
        if (unitPrice.signum() < 0) throw new IllegalArgumentException("price must be nonnegative");
    }
}

// File: model/Coupon.java
package edu.testing.quickcart.model;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
public record Coupon(String code, BigDecimal amountOff, LocalDate startDate, LocalDate endDate) {
    public Coupon {
        Objects.requireNonNull(code); Objects.requireNonNull(amountOff); Objects.requireNonNull(startDate); Objects.requireNonNull(endDate);
        if (code.isBlank()) throw new IllegalArgumentException("code must be nonblank");
        if (amountOff.signum() < 0) throw new IllegalArgumentException("amountOff must be nonnegative");
        if (endDate.isBefore(startDate)) throw new IllegalArgumentException("endDate before startDate");
    }
}

// File: model/CustomerTier.java
package edu.testing.quickcart.model;
public enum CustomerTier { STANDARD, GOLD }

// File: model/OrderQuote.java
package edu.testing.quickcart.model;
import java.math.BigDecimal;
public record OrderQuote(BigDecimal merchandise, BigDecimal shipping, BigDecimal tax, BigDecimal total) {}
```
~~~~
