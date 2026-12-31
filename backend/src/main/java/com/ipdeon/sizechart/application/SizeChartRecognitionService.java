package com.ipdeon.sizechart.application;

import org.springframework.stereotype.Service;

import com.ipdeon.image.application.ImageValidator;
import com.ipdeon.sizechart.domain.Chart;
import com.ipdeon.sizechart.domain.OptionResolver;
import com.ipdeon.sizechart.domain.SizeChartNormalizer;
import com.ipdeon.wardrobe.domain.Category;

@Service
public class SizeChartRecognitionService {
    private final ChartReader reader;
    private final DailyQuota quota;
    private final OptionResolver options = new OptionResolver();
    private final SizeChartNormalizer normalizer = new SizeChartNormalizer();

    public SizeChartRecognitionService(ChartReader reader, DailyQuota quota) {
        this.reader = reader;
        this.quota = quota;
    }

    public SizeChartNormalizer.Draft recognize(long memberId, Category category, byte[] image, String mediaType) {
        var validated = ImageValidator.validateWithWidth(image, mediaType);
        if (!reader.configured()) throw new ChartReader.Unavailable();
        quota.reserve(memberId);
        var chart = normalizer.orient(reader.read(validated.photo()), category);
        var analysis = options.analyze(chart);
        if (!analysis.targets().isEmpty()) {
            try {
                analysis = options.clarify(analysis, reader.ask(analysis));
            } catch (ChartReader.Unavailable | ChartReader.TimedOut | Chart.InvalidChart ignored) {
                // The initial draft retains the unresolved cells for manual review.
            }
        }
        return normalizer.draft(analysis, category, validated.width());
    }
}
