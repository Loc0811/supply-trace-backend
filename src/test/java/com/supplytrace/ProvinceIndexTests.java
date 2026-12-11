package com.supplytrace;
import com.supplytrace.geo.ProvinceIndex;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class ProvinceIndexTests {
    @Test void resolvesKnownPointsAndRejectsInvalidCoordinates() throws Exception {
        var index=new ProvinceIndex();
        assertThat(index.size()).isEqualTo(63);
        assertThat(index.lookup(21.0285,105.8542)).isPresent();
        assertThat(index.lookup(10.7769,106.7009)).isPresent();
        assertThat(index.lookup(0,0)).isEmpty();
        assertThatThrownBy(() -> index.lookup(Double.NaN,105)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> index.lookup(91,105)).isInstanceOf(IllegalArgumentException.class);
    }
}
