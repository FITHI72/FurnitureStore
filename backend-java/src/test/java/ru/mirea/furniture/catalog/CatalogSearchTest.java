package ru.mirea.furniture.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static ru.mirea.furniture.Fixtures.product;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.mirea.furniture.domain.Product;

class CatalogSearchTest {

    private final CatalogSearch search = new CatalogSearch();

    private final List<Product> catalog = List.of(
            product(1, "Диван «Осло»", 64990, 1, 230, 95, 80, false, 1, 5),
            product(2, "Диван малый «Скай»", 38990, 1, 160, 85, 82, false, 0, 1),
            product(3, "Шкаф «Модерн»", 12990, 2, 45, 40, 200, true, 1, 9),
            product(4, "Стул «Эймс»", 4990, 3, 47, 53, 82, true, 1, 9));

    private List<Long> ids(ProductCriteria criteria, ProductSort sort) {
        return search.search(catalog, criteria, sort, 1, 100).items().stream().map(Product::id).toList();
    }

    @Test
    void searchesByNameIgnoringCase() {
        assertThat(ids(new ProductCriteria().text("ДИВАН"), ProductSort.PRICE_ASC)).containsExactly(2L, 1L);
    }

    @Test
    void searchesBySku() {
        assertThat(ids(new ProductCriteria().text("x-003"), ProductSort.NAME)).containsExactly(3L);
    }

    @Test
    void filtersByPriceRangeInclusive() {
        ProductCriteria criteria = new ProductCriteria()
                .priceBetween(BigDecimal.valueOf(4990), BigDecimal.valueOf(38990));
        assertThat(ids(criteria, ProductSort.PRICE_ASC)).containsExactly(4L, 3L, 2L);
    }

    @Test
    void checksThatProductFitsIntoNiche() {
        // диван шириной 230 см не помещается в нишу 200 см
        assertThat(ids(new ProductCriteria().category(1L).fitsInto(200, null, null), ProductSort.NAME))
                .containsExactly(2L);
    }

    @Test
    void inStockOnlyDropsUnavailable() {
        assertThat(ids(new ProductCriteria().inStockOnly(true), ProductSort.NAME)).doesNotContain(2L);
    }

    @Test
    void emptyCriteriaMatchesEverything() {
        assertThat(ids(new ProductCriteria().text("  ").material(null).color(""), ProductSort.NAME)).hasSize(4);
    }

    @ParameterizedTest
    @CsvSource({"price_asc, 4;3;2;1", "price_desc, 1;2;3;4", "popular, 4;3;1;2", "unknown, 1;2;4;3"})
    void sortsByMode(String mode, String expected) {
        List<Long> order = ids(new ProductCriteria(), ProductSort.fromCode(mode));
        assertThat(order).containsExactlyElementsOf(
                java.util.Arrays.stream(expected.split(";")).map(Long::valueOf).toList());
    }

    @Test
    void paginates() {
        PageResult<Product> page = search.search(catalog, new ProductCriteria(), ProductSort.PRICE_ASC, 2, 3);
        assertThat(page.total()).isEqualTo(4);
        assertThat(page.items()).extracting(Product::id).containsExactly(1L);
    }

    @Test
    void pageBeyondEndIsEmptyAndSizeIsLimited() {
        PageResult<Product> page = search.search(catalog, new ProductCriteria(), ProductSort.NAME, 10, 1000);
        assertThat(page.items()).isEmpty();
        assertThat(page.pageSize()).isEqualTo(CatalogSearch.MAX_PAGE_SIZE);
    }

    @Test
    void filterValues() {
        var values = search.filterValues(catalog);
        assertThat(values.get("materials")).isEqualTo(List.of("ЛДСП"));
        assertThat(search.filterValues(List.of()).get("price_range").toString()).contains("0");
    }
}
