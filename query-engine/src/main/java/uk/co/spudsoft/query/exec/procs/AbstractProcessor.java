/*
 * Copyright (C) 2025 jtalbut
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package uk.co.spudsoft.query.exec.procs;

import io.micrometer.core.instrument.MeterRegistry;
import io.vertx.core.Vertx;
import org.slf4j.Logger;
import uk.co.spudsoft.query.defn.SourcePipeline;
import uk.co.spudsoft.query.exec.Auditor;
import uk.co.spudsoft.query.exec.ProcessorInstance;
import uk.co.spudsoft.query.exec.Types;
import uk.co.spudsoft.query.exec.context.PipelineContext;
import uk.co.spudsoft.query.logging.Log;

/**
 * Base class for {@link ProcessorInstance} implementations.
 * @author jtalbut
 */
public abstract class AbstractProcessor implements ProcessorInstance {

  /**
   * The wrapped logger to use for any logging.
   */
  protected final Log logger;
  
  /**
   * The Vert.x instance.
   */
  protected final Vertx vertx;
  
  /**
   * MeterRegistry for production of processor-specific metrics.
   */
  protected final MeterRegistry meterRegistry;
  
  /**
   * The auditor that the source should use for recording details of the data accessed.
   */
  protected final Auditor auditor;
  
  /**
   * The context in which this {@link SourcePipeline} is being run.
   */
  protected final PipelineContext pipelineContext;
  
  /**
   * The name of the processor.
   */
  protected final String name;
  

  /**
   * Constructor.
   * 
   * The name passed in will be used as-is and should be either the name configured in the definition file or
   * a constructed name based on the JSON path to the processor in the definition file.
   * 
   * In both cases the name should already have any parent processor name prepended to it.
   * In this way, if processors are not explicitly named, the name used should be a full JsonPath to it.
   * 
   * @param logger  The slf4j logger that should be used (so that log messages identify the child class).
   * @param vertx the Vert.x instance.
   * @param meterRegistry MeterRegistry for production of processor-specific metrics.
   * @param auditor The auditor that the source should use for recording details of the data accessed.

* @param pipelineContext The context in which this {@link SourcePipeline} is being run.
   * @param name The name of the processor.
   */
  protected AbstractProcessor(Logger logger, Vertx vertx, MeterRegistry meterRegistry, Auditor auditor, PipelineContext pipelineContext, String name) {
    this.logger = new Log(logger, pipelineContext);
    this.vertx = vertx;
    this.meterRegistry = meterRegistry;
    this.auditor = auditor;
    this.pipelineContext = pipelineContext;
    this.name = name;
  }

  @Override
  public String getName() {
    return name;
  }

  /**
   * Check a column against the stream's schema before processing any rows.
   * @param types The columns supplied by the stream.
   * @param stream The stream's role in this processor.
   * @param column The required column key.
   * @throws IllegalArgumentException if the column is missing.
   */
  protected void requireColumn(Types types, String stream, String column) {
    if (!types.keySet().contains(column)) {
      throw new IllegalArgumentException("Column '" + column + "' not found in " + stream + " for processor " + name);
    }
  }
  
}
