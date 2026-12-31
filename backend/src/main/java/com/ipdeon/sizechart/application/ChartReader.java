package com.ipdeon.sizechart.application;

import java.util.List;

import com.ipdeon.image.application.ImageValidator.Photo;
import com.ipdeon.sizechart.domain.Chart;
import com.ipdeon.sizechart.domain.OptionResolver.Analysis;
import com.ipdeon.sizechart.domain.OptionResolver.Answer;

public interface ChartReader {
    boolean configured();
    Chart read(Photo photo);
    List<Answer> ask(Analysis analysis);

    class Unavailable extends RuntimeException {}
    class TimedOut extends RuntimeException {}
}
