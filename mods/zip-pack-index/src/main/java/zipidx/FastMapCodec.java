package zipidx;

import com.google.common.collect.ImmutableMap;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.codecs.UnboundedMapCodec;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * UnboundedMapCodec looks every new key up in an unsorted array, so a "space" font with 16,000 characters costs
 * hundreds of millions of comparisons. Reads into a hash map; anything unusual goes to the original, errors included.
 */
public record FastMapCodec<K, V>(UnboundedMapCodec<K, V> original) implements Codec<Map<K, V>> {
	@Override
	public <T> DataResult<Pair<Map<K, V>, T>> decode(DynamicOps<T> ops, T input) {
		Optional<MapLike<T>> map = ops.getMap(input).result();
		if (map.isPresent()) {
			Map<K, V> read = new LinkedHashMap<>();
			boolean ok = true;
			for (Iterator<Pair<T, T>> it = map.get().entries().iterator(); ok && it.hasNext();) {
				Pair<T, T> entry = it.next();
				Optional<K> key = original.keyCodec().parse(ops, entry.getFirst()).result();
				Optional<V> value = original.elementCodec().parse(ops, entry.getSecond()).result();
				ok = key.isPresent() && value.isPresent() && read.put(key.get(), value.get()) == null;
			}
			if (ok) {
				return DataResult.success(Pair.of(ImmutableMap.copyOf(read), input));
			}
		}
		return original.decode(ops, input);
	}

	@Override
	public <T> DataResult<T> encode(Map<K, V> input, DynamicOps<T> ops, T prefix) {
		return original.encode(input, ops, prefix);
	}
}
